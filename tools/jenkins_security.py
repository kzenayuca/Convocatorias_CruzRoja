"""OWASP ZAP Automation Framework on owned, disposable loopback applications."""

import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
import urllib.request

from jenkins_ci import ROOT, application, free_port, verify_database_url


def local_origin(value):
    if not re.fullmatch(r"http://127\.0\.0\.1:[1-9]\d{0,4}", value):
        raise ValueError("ZAP solo admite los origenes temporales del build.")
    if int(value.rsplit(":", 1)[1]) > 65535:
        raise ValueError("Puerto ZAP invalido.")
    return value


def plan_for(api, web, token, reports, policy):
    api, web = local_origin(api), local_origin(web)
    context = "convocatorias-ci"
    # ZAP 2.17+ spiders every URL of its context; the API root requires a token (401),
    # which is a warning under failOnWarning. The spider gets a web-only context.
    web_context = "convocatorias-web"
    return {
        "env": {
            "contexts": [{"name": context, "urls": [api, web],
                          "includePaths": [re.escape(api) + "/.*", re.escape(web) + "/.*"]},
                         {"name": web_context, "urls": [web],
                          "includePaths": [re.escape(web) + "/.*"]}],
            "parameters": {"failOnError": True, "failOnWarning": True,
                           "continueOnFailure": False, "progressToStdout": False},
        },
        "jobs": [
            {"type": "replacer", "rules": [{
                "description": "Bearer exclusivo del backend temporal",
                "url": re.escape(api) + r"/api/v1/(?!auth/(?:login|register)).*",
                "matchType": "req_header", "matchString": "Authorization",
                "matchRegex": False, "replacementString": "Bearer " + token,
            }]},
            {"type": "requestor", "requests": [
                {"url": api + "/api/v1/auth/me", "method": "GET", "responseCode": 200},
                {"url": web + "/", "method": "GET", "responseCode": 200},
            ]},
            {"type": "openapi", "parameters": {
                "apiUrl": api + "/v3/api-docs", "targetUrl": api, "context": context}},
            {"type": "spider", "parameters": {
                "context": web_context, "url": web, "maxDuration": policy["spiderMinutes"]}},
            {"type": "passiveScan-wait", "parameters": {"maxDuration": 1}},
            {"type": "activeScan", "parameters": {
                "context": context, "maxScanDurationInMins": policy["activeScanMinutes"],
                "maxRuleDurationInMins": 1}},
            {"type": "passiveScan-wait", "parameters": {"maxDuration": 1}},
            *[{"type": "report", "alwaysRun": True, "parameters": {
                "template": template, "reportDir": str(reports), "reportFile": filename,
                "reportTitle": "Convocatorias CI", "displayReport": False}}
              for template, filename in (("traditional-json", "zap.json"),
                                         ("traditional-html", "zap.html"))],
            {"type": "exitStatus", "parameters": {
                "errorLevel": "High", "warnLevel": "High",
                "okExitValue": 0, "errorExitValue": 1, "warnExitValue": 1}},
        ],
    }


def check_report(report, threshold):
    data = json.loads(report.read_text(encoding="utf-8"))
    sites = data.get("site")
    if not isinstance(sites, list) or not sites:
        raise ValueError("ZAP no produjo sitios analizados; no es evidencia valida.")
    alerts = [alert for site in sites for alert in site.get("alerts", [])]
    if any(int(alert["riskcode"]) >= threshold for alert in alerts):
        raise ValueError("ZAP detecto alertas bloqueantes; revisar el informe.")
    return len(alerts)


def run():
    if not os.environ.get("ZAP_HOME"):
        raise ValueError("Configurar ZAP_HOME con la instalacion ZAP del usuario Jenkins.")
    home = Path(os.environ["ZAP_HOME"]).resolve()
    executable = home / ("zap.bat" if os.name == "nt" else "zap.sh")
    if not executable.is_file():
        raise ValueError("ZAP_HOME debe contener zap.bat o zap.sh.")
    policy = json.loads((ROOT / "security/zap/policy.json").read_text())
    reports = ROOT / "backend/target/security/reports"
    reports.mkdir(parents=True, exist_ok=True)
    for name in ("zap.json", "zap.html"):
        (reports / name).unlink(missing_ok=True)
    launcher = ["cmd", "/c", str(executable)] if os.name == "nt" else ["bash", str(executable)]
    with application("security", frontend=True) as runtime:
        verify_database_url(runtime["database"], "security")
        login = urllib.request.Request(
            runtime["api"] + "/api/v1/auth/login",
            data=json.dumps({"email": "jefatura@demo.pe", "password": "convocatorias"}).encode(),
            headers={"Content-Type": "application/json"})
        with urllib.request.urlopen(login, timeout=15) as response:
            token = json.load(response)["accessToken"]
        # The file contains a demo JWT: private temporary directory, never archived.
        with tempfile.TemporaryDirectory(prefix="convocatorias-zap-") as private:
            plan = Path(private) / "plan.yaml"
            plan.write_text(json.dumps(
                plan_for(runtime["api"], runtime["web"], token, reports, policy)),
                encoding="utf-8")  # JSON is also valid YAML.
            log = Path(private) / "console.log"
            try:
                with log.open("w", encoding="utf-8") as output:
                    result = subprocess.run(
                        [*launcher, "-cmd", "-dir", str(Path(private) / "home"),
                         "-host", "127.0.0.1", "-port", str(free_port()),
                         "-autorun", str(plan)], cwd=home, stdout=output,
                        stderr=subprocess.STDOUT, timeout=400, check=False)
            finally:
                # Remove credentials from diagnostics/reports before Jenkins can archive them.
                for file in [log, *reports.glob("*")]:
                    if file.is_file():
                        text = file.read_text(encoding="utf-8", errors="replace")
                        file.write_text(text.replace(token, "[REDACTED]"), encoding="utf-8")
                if log.exists():
                    (reports / "execution.log").write_text(log.read_text(), encoding="utf-8")
            if result.returncode:
                raise ValueError(f"ZAP fallo ({result.returncode}); revisar execution.log.")
            alerts = check_report(reports / "zap.json", policy["blockRiskAtOrAbove"])
            print(f"ZAP finalizado: {alerts} alertas para revision, sin riesgo bloqueante.")
