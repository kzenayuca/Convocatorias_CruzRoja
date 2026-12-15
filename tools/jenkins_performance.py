"""Run a small, repeatable JMeter load check against this build's isolated backend."""

import csv
import hashlib
import os
from pathlib import Path
import re
import shutil
import socket
import subprocess
import sys
import time
import urllib.error
import urllib.request
import zipfile

from jenkins_ci import verify_database_url


JMETER_VERSION = "5.6.3"
JMETER_BASE = f"https://archive.apache.org/dist/jmeter/binaries/apache-jmeter-{JMETER_VERSION}.zip"
ROOT = Path(__file__).resolve().parents[1]
TARGET = ROOT / "backend" / "target" / "performance"
PLAN = ROOT / "performance" / "jmeter" / "health-load-test.jmx"


def download(url, destination):
    request = urllib.request.Request(url, headers={"User-Agent": "Convocatorias-Jenkins/1.0"})
    with urllib.request.urlopen(request, timeout=60) as response, destination.open("wb") as output:
        shutil.copyfileobj(response, output)


def jmeter_executable():
    install = TARGET / "tools" / f"apache-jmeter-{JMETER_VERSION}"
    executable = install / "bin" / ("jmeter.bat" if os.name == "nt" else "jmeter")
    if executable.exists():
        return executable

    TARGET.mkdir(parents=True, exist_ok=True)
    tools_dir = TARGET / "tools"
    tools_dir.mkdir(parents=True, exist_ok=True)
    archive = tools_dir / f"apache-jmeter-{JMETER_VERSION}.zip"
    checksum_file = tools_dir / f"apache-jmeter-{JMETER_VERSION}.zip.sha512"
    download(JMETER_BASE, archive)
    download(JMETER_BASE + ".sha512", checksum_file)
    checksum_text = checksum_file.read_text(encoding="ascii")
    match = re.search(r"(?i)\b[0-9a-f]{128}\b", checksum_text)
    if not match:
        raise RuntimeError("No se pudo leer el SHA-512 publicado para JMeter.")
    expected = match.group(0).lower()
    digest = hashlib.sha512(archive.read_bytes()).hexdigest()
    if digest != expected:
        raise RuntimeError("La verificación SHA-512 de JMeter falló.")

    with zipfile.ZipFile(archive) as bundle:
        root = install.resolve()
        for member in bundle.infolist():
            destination = (tools_dir / member.filename).resolve()
            if destination != root and root not in destination.parents:
                raise RuntimeError("El archivo de JMeter contiene una ruta insegura.")
        bundle.extractall(tools_dir)
    if not executable.is_file():
        raise RuntimeError("La distribución descargada no contiene el ejecutable JMeter.")
    return executable


def wait_for_health(process, log_path):
    url = "http://127.0.0.1:8084/api/v1/health"
    deadline = time.monotonic() + 90
    while time.monotonic() < deadline:
        if process.poll() is not None:
            raise RuntimeError(f"El backend terminó antes de iniciar; revisar {log_path}.")
        try:
            with urllib.request.urlopen(url, timeout=3) as response:
                if response.status == 200 and b'"status":"UP"' in response.read():
                    return
        except (OSError, urllib.error.URLError):
            pass
        time.sleep(2)
    raise RuntimeError(f"El backend no estuvo listo en 90 segundos; revisar {log_path}.")


def run():
    database_url = os.environ["TEST_DB_URL"]
    if not database_url.startswith("jdbc:postgresql://127.0.0.1:"):
        raise RuntimeError("JMeter solo puede usar la base aislada del build Jenkins.")
    verify_database_url(database_url)

    jars = list((ROOT / "backend" / "target").glob("convocatorias-backend-*.jar"))
    if len(jars) != 1:
        raise RuntimeError("Se esperaba exactamente un JAR ejecutable del backend.")
    with socket.socket() as probe:
        probe.bind(("127.0.0.1", 8084))

    results = TARGET / "results"
    report = TARGET / "report"
    if report.exists():
        shutil.rmtree(report)
    results.mkdir(parents=True, exist_ok=True)
    jtl = results / "health-load-test.jtl"
    jtl.unlink(missing_ok=True)
    application_log = results / "application.log"
    environment = {
        **os.environ,
        "DB_URL": database_url,
        "DB_USER": os.environ["TEST_DB_USER"],
        "DB_PASSWORD": os.environ["TEST_DB_PASSWORD"],
    }
    with application_log.open("w", encoding="utf-8") as log:
        application = subprocess.Popen(
            ["java", "-jar", str(jars[0]), "--server.address=127.0.0.1", "--server.port=8084"],
            env=environment, stdout=log, stderr=subprocess.STDOUT,
        )
        try:
            wait_for_health(application, application_log)
            executable = jmeter_executable()
            command = [
                str(executable), "-n", "-t", str(PLAN), "-l", str(jtl), "-e", "-o", str(report),
                "-Jhost=127.0.0.1", "-Jport=8084", "-Jusers=10", "-Jloops=10",
            ]
            result = subprocess.run(command, cwd=ROOT, timeout=300, check=False)
            if result.returncode:
                raise RuntimeError(f"JMeter terminó con código {result.returncode}; revisar su salida.")
            with jtl.open(newline="", encoding="utf-8") as samples:
                rows = list(csv.DictReader(samples))
            failures = sum(row.get("success", "").lower() != "true" for row in rows)
            if len(rows) != 100 or failures:
                raise RuntimeError(
                    f"JMeter registró {len(rows)} solicitudes y {failures} errores; se esperaban 100 sin errores."
                )
            print(f"JMeter: {len(rows)} solicitudes, 0 errores. CSV: {jtl}; informe HTML: {report / 'index.html'}")
        finally:
            application.terminate()
            try:
                application.wait(timeout=20)
            except subprocess.TimeoutExpired:
                application.kill()
                application.wait(timeout=10)


if __name__ == "__main__":
    try:
        run()
    except (KeyError, OSError, RuntimeError, subprocess.SubprocessError, zipfile.BadZipFile) as error:
        print(f"JMeter CI: {error}", file=sys.stderr)
        raise SystemExit(1)
