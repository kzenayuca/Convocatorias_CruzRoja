"""Small, cross-platform Jenkins entry point; every test owns its disposable data."""

from contextlib import contextmanager, ExitStack
import hashlib
import json
import os
from pathlib import Path
import socket
import subprocess
import sys
import time
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ElementTree

from ci_sonar import Sonar, properties, verify_coverage_inputs, wait_for_server


ROOT = Path(__file__).resolve().parents[1]
OWNER_LABEL = "pe.cruzroja.ci.owner"
ROLES = ("", "e2e", "api", "performance", "security")
EVIDENCE = ROOT / "backend/target/jenkins-evidence"
BROWSER_REPORT = ROOT / (
    "backend/target/e2e-reports/TEST-pe.cruzroja.convocatorias.ui.BrowserTest.xml")
COLLECTIONS = ("Membresia", "Administracion", "Operaciones", "Comunicaciones")


def owner():
    value = os.environ.get("BUILD_URL")
    if not value:
        raise ValueError("Falta BUILD_URL: ejecutar desde Jenkins, no contra una base personal.")
    return value


def container_name(role=""):
    if role not in ROLES:
        raise ValueError("Rol de base de pruebas desconocido.")
    name = "convocatorias-ci-" + hashlib.sha256(owner().encode()).hexdigest()[:16]
    return f"{name}-{role}" if role else name


def docker(*arguments, check=True):
    result = subprocess.run(
        ["docker", *arguments], capture_output=True, text=True, check=False, timeout=180)
    if check and result.returncode:
        raise ValueError(f"Docker fallo: {result.stderr.strip() or result.stdout.strip()}")
    return result


def database_url(mapping):
    lines = mapping.strip().splitlines()
    if len(lines) != 1 or not lines[0].startswith("127.0.0.1:"):
        raise ValueError("PostgreSQL debe publicar un unico puerto en localhost.")
    port = int(lines[0].rsplit(":", 1)[1])
    if not 1 <= port <= 65535:
        raise ValueError("Puerto de PostgreSQL invalido.")
    return f"jdbc:postgresql://127.0.0.1:{port}/convocatorias"


def db_start(role=""):
    name = container_name(role)
    docker(
        "run", "--detach", "--rm", "--name", name,
        "--label", f"{OWNER_LABEL}={owner()}",
        "--publish", "127.0.0.1::5432",
        "--env", "POSTGRES_DB=convocatorias",
        "--env", "POSTGRES_USER=convocatorias",
        "--env", "POSTGRES_PASSWORD=convocatorias", "postgres:16.4-alpine")
    deadline = time.monotonic() + 120
    while True:
        ready = docker("exec", name, "pg_isready", "-U", "convocatorias",
                       "-d", "convocatorias", check=False)
        if ready.returncode == 0:
            return database_url(docker("port", name, "5432/tcp").stdout)
        if time.monotonic() >= deadline:
            raise ValueError("PostgreSQL no estuvo listo en 120 segundos.")
        time.sleep(2)


def remove_owned_container(name):
    inspection = docker("container", "inspect", name, check=False)
    if inspection.returncode:
        if not any(message in inspection.stderr.lower()
                   for message in ("no such object", "no such container")):
            raise ValueError("No se pudo comprobar el contenedor: " + inspection.stderr.strip())
        docker("info", "--format", "{{.ServerVersion}}")
        return
    labels = json.loads(inspection.stdout)[0]["Config"].get("Labels") or {}
    if labels.get(OWNER_LABEL) != owner():
        raise ValueError("Contenedor ajeno: se rechaza su eliminacion.")
    docker("rm", "--force", "--volumes", name)


def db_stop():
    errors = []
    for role in ROLES:
        try:
            remove_owned_container(container_name(role))
        except (ValueError, OSError, subprocess.SubprocessError) as error:
            errors.append(str(error))
    if errors:
        raise ValueError(" ".join(errors))


def verify_database_url(url, role=""):
    name = container_name(role)
    containers = json.loads(docker("container", "inspect", name).stdout)
    labels = containers[0]["Config"].get("Labels") or {}
    if labels.get(OWNER_LABEL) != owner():
        raise ValueError("La base no pertenece a este build.")
    expected = database_url(docker("port", name, "5432/tcp").stdout)
    if url != expected:
        raise ValueError("TEST_DB_URL no coincide con la base de este build.")


def sonar_check():
    verify_coverage_inputs()
    client = Sonar(os.environ["SONAR_HOST_URL"], token=os.environ["SONAR_TOKEN"])
    wait_for_server(client)
    project = properties("sonar-project.properties")["sonar.projectKey"]
    client.request("/api/components/show?" + urllib.parse.urlencode({"component": project}))
    Path("backend/target/sonar/report-task.txt").unlink(missing_ok=True)
    print("SonarQube listo; no se modifica el servidor ni su Quality Gate.")


def free_port():
    with socket.socket() as probe:
        probe.bind(("127.0.0.1", 0))
        return probe.getsockname()[1]


def wait_ready(process, url, seconds, name, ready):
    deadline = time.monotonic() + seconds
    while True:
        if process.poll() is not None:
            raise ValueError(f"{name} termino antes de estar listo; revisar sus logs.")
        try:
            with urllib.request.urlopen(url, timeout=3) as response:
                if ready(response):
                    return
        except (OSError, ValueError):
            pass
        if time.monotonic() >= deadline:
            raise ValueError(f"{name} no estuvo listo en {seconds} segundos.")
        time.sleep(2)


def stop(process):
    if process.poll() is not None:
        return
    process.terminate()
    try:
        process.wait(timeout=20)
    except subprocess.TimeoutExpired:
        process.kill()
        process.wait(timeout=10)


def maven_command(*arguments):
    if os.name == "nt":
        return ["cmd", "/c", "mvnw.cmd", *arguments]
    return ["bash", "./mvnw", *arguments]


def single_jar():
    jars = list((ROOT / "backend/target").glob("convocatorias-backend-*.jar"))
    if len(jars) != 1:
        raise ValueError("Se esperaba exactamente un JAR ejecutable del backend.")
    return jars[0].resolve()


@contextmanager
def application(role, frontend=False):
    """Keep live process handles in one invocation: no detached PID files or kill-all."""
    jar = single_jar()
    api_port, web_port = free_port(), free_port()
    while web_port == api_port:
        web_port = free_port()
    api_url, web_url = f"http://127.0.0.1:{api_port}", f"http://127.0.0.1:{web_port}"
    EVIDENCE.mkdir(parents=True, exist_ok=True)
    processes = []
    with ExitStack() as logs:
        try:
            database = db_start(role)
            verify_database_url(database, role)
            api = subprocess.Popen(
                ["java", "-jar", str(jar), "--server.address=127.0.0.1",
                 f"--server.port={api_port}"],
                env={**os.environ, "DB_URL": database, "DB_USER": "convocatorias",
                     "DB_PASSWORD": "convocatorias", "SPRING_PROFILES_ACTIVE": "local-demo",
                     "OPERATIONS_MAINTENANCE_SCHEDULING_ENABLED": "false"},
                stdout=logs.enter_context((EVIDENCE / f"{role}-backend.log").open(
                    "w", encoding="utf-8")), stderr=subprocess.STDOUT)
            processes.append(api)
            wait_ready(api, api_url + "/api/v1/health", 120, "API",
                       lambda response: json.load(response).get("status") == "UP")
            if frontend:
                web = subprocess.Popen(
                    ["node", "node_modules/vite/bin/vite.js", "--host", "127.0.0.1",
                     "--port", str(web_port), "--strictPort"], cwd=ROOT / "frontend",
                    env={**os.environ, "API_PROXY_TARGET": api_url},
                    stdout=logs.enter_context((EVIDENCE / f"{role}-frontend.log").open(
                        "w", encoding="utf-8")), stderr=subprocess.STDOUT)
                processes.append(web)
                wait_ready(web, web_url, 60, "Vite", lambda response: response.status == 200)
            yield {"api": api_url, "web": web_url, "database": database, "role": role}
        finally:
            errors = []
            for process in reversed(processes):
                try:
                    stop(process)
                except (OSError, subprocess.SubprocessError) as error:
                    errors.append(str(error))
            try:
                remove_owned_container(container_name(role))
            except (ValueError, OSError, subprocess.SubprocessError) as error:
                errors.append(str(error))
            if errors:
                # Do not mask a test failure, but never report a clean success after failed cleanup.
                if sys.exc_info()[0] is None:
                    raise ValueError("Limpieza incompleta: " + "; ".join(errors))
                print("Limpieza incompleta: " + "; ".join(errors), file=sys.stderr)


def verify_browser_report():
    if not BROWSER_REPORT.is_file():
        raise ValueError("Falta el reporte JUnit de BrowserTest.")
    suite = ElementTree.parse(BROWSER_REPORT).getroot()
    counts = {key: int(suite.get(key, "0")) for key in ("tests", "skipped", "failures", "errors")}
    if counts["tests"] == 0 or counts["skipped"] or counts["failures"] or counts["errors"]:
        raise ValueError(f"BrowserTest no se ejecuto completo: {counts}")
    return counts["tests"]


def e2e():
    BROWSER_REPORT.unlink(missing_ok=True)
    with application("e2e", frontend=True) as runtime:
        result = subprocess.run(
            maven_command("-B", "-ntp", "-Pe2e", "-Dtest=BrowserTest",
                          f"-De2e.url={runtime['web']}", "test"),
            cwd=ROOT / "backend", check=False, timeout=360)
        if result.returncode:
            raise ValueError(f"Selenium fallo (exit {result.returncode}).")
        print(f"Selenium: {verify_browser_report()} pruebas ejecutadas sin omitir.")


def api_tests():
    runner = ROOT / "tools/ci/run-newman.cjs"
    reports = ROOT / "backend/target/postman"
    for name in COLLECTIONS:
        (reports / f"{name.lower()}.xml").unlink(missing_ok=True)
    with application("api") as runtime:
        # This address is produced here, never accepted from a user-supplied environment.
        prepare_api_database(runtime)
        subprocess.run(
            ["node", str(runner), runtime["api"] + "/api/v1"],
            cwd=ROOT, check=True, timeout=600)
        verify_api_reports(reports)

def prepare_api_database(runtime):
    if runtime["role"] != "api":
        raise ValueError("Los fixtures Newman solo se preparan en la base API.")
    verify_database_url(runtime["database"], "api")
    # Fresh, owned API database only. Preserve configured values, nullable production
    # contracts and audit fields. Never add defaults to production migrations.
    docker("exec", container_name("api"), "psql", "-U", "convocatorias",
           "-d", "convocatorias", "-v", "ON_ERROR_STOP=1", "-c",
           """UPDATE volunteer_hour_targets
              SET hours = CASE condition WHEN 'FORMACION' THEN 200 ELSE 100 END
              WHERE hours IS NULL AND condition IN ('FORMACION', 'GRADUADO');""")


def verify_api_reports(directory):
    for name in COLLECTIONS:
        report = directory / f"{name.lower()}.xml"
        if not report.is_file():
            raise ValueError(f"Falta JUnit Newman: {name}.")
        tree = ElementTree.parse(report)
        cases = tree.findall(".//testcase")
        if not cases or any(case.find(tag) is not None
                            for case in cases for tag in ("skipped", "failure", "error")):
            raise ValueError(f"JUnit Newman vacio, omitido o fallido: {name}.")


def smoke_test():
    # Kept as a diagnostic command; Selenium/API stages already smoke-test the same JAR.
    with application("api"):
        print("JAR: HTTP 200 y status UP en una base exclusiva.")


def main():
    def performance():
        from jenkins_performance import run
        run()

    def security():
        from jenkins_security import run
        run()

    operations = {
        "db-start": db_start, "db-stop": db_stop, "sonar-check": sonar_check,
        "smoke-test": smoke_test, "e2e": e2e, "api-tests": api_tests,
        "performance-test": performance, "security-test": security,
    }
    try:
        if len(sys.argv) != 2 or sys.argv[1] not in operations:
            raise ValueError("Uso: jenkins_ci.py " + "|".join(operations))
        result = operations[sys.argv[1]]()
        if result:
            print(result)
        return 0
    except (ValueError, KeyError, OSError, subprocess.SubprocessError,
            ElementTree.ParseError) as error:
        print(f"Jenkins CI: {error}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
