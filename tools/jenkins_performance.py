"""Sharmely's health test plus a bounded, authenticated regression journey."""

import csv
import hashlib
import json
import math
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import urllib.request
import zipfile

from jenkins_ci import ROOT, application


JMETER_VERSION = "5.6.3"
JMETER_BASE = f"https://archive.apache.org/dist/jmeter/binaries/apache-jmeter-{JMETER_VERSION}.zip"
TARGET = ROOT / "backend/target/performance"


def download(url, destination):
    request = urllib.request.Request(url, headers={"User-Agent": "Convocatorias-Jenkins/1.0"})
    with urllib.request.urlopen(request, timeout=60) as response, destination.open("wb") as output:
        shutil.copyfileobj(response, output)


def jmeter_executable():
    # clean removes target, not this user cache. JMETER_HOME can reuse an existing installation.
    if os.environ.get("JMETER_HOME"):
        install = Path(os.environ["JMETER_HOME"])
    else:
        cache = Path.home() / ".cache/convocatorias/jmeter"
        install = cache / f"apache-jmeter-{JMETER_VERSION}"
        if not (install / "bin/jmeter.bat").is_file():
            cache.mkdir(parents=True, exist_ok=True)
            archive = cache / f"apache-jmeter-{JMETER_VERSION}.zip"
            checksum = archive.with_suffix(".zip.sha512")
            download(JMETER_BASE, archive)
            download(JMETER_BASE + ".sha512", checksum)
            match = re.search(r"(?i)\b[0-9a-f]{128}\b", checksum.read_text(encoding="ascii"))
            if not match or hashlib.sha512(archive.read_bytes()).hexdigest() != match.group().lower():
                raise ValueError("La verificacion SHA-512 de JMeter fallo.")
            with zipfile.ZipFile(archive) as bundle:
                root = install.resolve()
                for member in bundle.infolist():
                    destination = (cache / member.filename).resolve()
                    if destination != root and root not in destination.parents:
                        raise ValueError("Ruta insegura en la distribucion JMeter.")
                bundle.extractall(cache)
    executable = install / "bin" / ("jmeter.bat" if os.name == "nt" else "jmeter")
    if not executable.is_file():
        raise ValueError("JMETER_HOME no contiene JMeter.")
    return executable


def evaluate(jtl, expected, thresholds):
    with jtl.open(newline="", encoding="utf-8") as samples:
        rows = list(csv.DictReader(samples))
    observed = {}
    for row in rows:
        observed.setdefault(row["label"], []).append(row)
    if {label: len(group) for label, group in observed.items()} != expected:
        raise ValueError("Muestras incompletas: no se ejecutaron todos los recorridos JMeter.")
    summary = {}
    for label, group in observed.items():
        failures = sum(row["success"].lower() != "true" for row in group)
        times = sorted(float(row["elapsed"]) for row in group)
        p95 = times[math.ceil(len(times) * .95) - 1]
        summary[label] = {"samples": len(group), "errors": failures, "p95Milliseconds": p95}
    # Write failures as evidence too.
    destination = jtl.with_suffix(".summary.json")
    destination.write_text(json.dumps(summary, indent=2), encoding="utf-8")
    if any(v["errors"] / v["samples"] > thresholds["maxErrorRate"] or
           v["p95Milliseconds"] > thresholds["p95Milliseconds"] for v in summary.values()):
        raise ValueError("JMeter incumple errores o P95; revisar el resumen, no solo su exit code.")
    return summary


def run():
    thresholds = json.loads((ROOT / "performance/jmeter/thresholds.json").read_text())
    executable = jmeter_executable()
    launcher = ["cmd", "/c", str(executable)] if os.name == "nt" else ["bash", str(executable)]
    results = TARGET / "results"
    results.mkdir(parents=True, exist_ok=True)
    with application("performance") as runtime:
        port = runtime["api"].rsplit(":", 1)[1]
        for name, plan, expected, arguments in [
            ("health", "health-load-test.jmx", {"Health endpoint": 100},
             ["-Jhost=127.0.0.1", f"-Jport={port}", "-Jusers=10", "-Jloops=10"]),
            ("journey", "journey.jmx",
             {label: thresholds["users"] * thresholds["loops"]
              for label in ("Login", "Listado", "Detalle", "Horas")},
             [f"-Jbase={runtime['api']}", f"-Jusers={thresholds['users']}",
              f"-Jloops={thresholds['loops']}",
              f"-Jscript={ROOT / 'performance/jmeter/request.groovy'}"]),
        ]:
            jtl = results / f"{name}.jtl"
            jtl.unlink(missing_ok=True)
            report = TARGET / "report" / name
            report.parent.mkdir(parents=True, exist_ok=True)
            if report.exists():
                shutil.rmtree(report)  # Only this build's generated report.
            subprocess.run(
                [*launcher, "-n", "-t", str(ROOT / "performance/jmeter" / plan),
                 "-l", str(jtl), "-j", str(results / f"{name}.log"),
                 "-e", "-o", str(report), *arguments],
                cwd=ROOT, timeout=180, check=True)
            evaluate(jtl, expected, thresholds)
            print(f"JMeter {name}: muestras completas y presupuesto de regresion aprobado.")


if __name__ == "__main__":
    try:
        run()
    except (ValueError, OSError, subprocess.SubprocessError, zipfile.BadZipFile) as error:
        print(f"JMeter CI: {error}", file=sys.stderr)
        raise SystemExit(1)
