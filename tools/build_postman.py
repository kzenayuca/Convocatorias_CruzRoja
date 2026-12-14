#!/usr/bin/env python3
"""Genera exportaciones Postman reproducibles sin tocar las colecciones anteriores."""
import argparse
import json
import uuid
from pathlib import Path

from postman.scenarios import COLLECTIONS

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "tools" / "postman"
OUTPUT = ROOT / "docs" / "api" / "jwt"
NAMESPACE = uuid.UUID("d8d41f2c-575f-409f-a0e6-a069098e68d1")


def identifier(value):
    return str(uuid.uuid5(NAMESPACE, value))


def script(scenario, phase):
    return {
        "listen": "prerequest" if phase == "given" else "test",
        "script": {"type": "text/javascript", "exec": (
            "const scenario = " + json.dumps(scenario, ensure_ascii=False) + ";\n"
            + (SOURCE / "common.js").read_text(encoding="utf-8") + "\n"
            + (SOURCE / f"{phase}.js").read_text(encoding="utf-8")
        ).splitlines()},
    }


def request(scenario):
    description = (
        f"**ID:** {scenario['id']}\n\n"
        f"**Dado:** {scenario['given']}\n\n"
        f"**Cuando:** `{scenario['method']} {scenario['path']}`\n\n"
        f"**Entonces:** HTTP {scenario['status']}. {scenario['then']}\n\n"
        "**Estado:** Implementado; ejecución contra backend real pendiente.\n\n"
        "**Seguridad:** JWT en variables locales; sin cookies ni CSRF.\n"
        + ("**Escrituras:** requiere `allowWrites=true` sobre una base desechable.\n" if scenario.get("writes") else "")
    )
    value = {
        "method": scenario["method"],
        "description": description,
        "auth": ({"type": "noauth"} if scenario["role"] == "none" else
                 {"type": "bearer", "bearer": [{"key": "token", "value": "{{accessToken}}", "type": "string"}]}),
        "header": [{"key": "Accept", "value": "application/pdf" if "pdf" in scenario.get("checks", []) else "application/json"}],
        "url": "{{baseUrl}}" + scenario["path"],
    }
    if "body" in scenario or "bodyKind" in scenario:
        value["header"].append({"key": "Content-Type", "value": "application/json"})
        value["body"] = {"mode": "raw", "raw": "{{requestBody}}", "options": {"raw": {"language": "json"}}}
    return {
        "id": identifier(scenario["id"]), "name": scenario["name"],
        "protocolProfileBehavior": {"disableCookies": True},
        "event": [script(scenario, "given"), script(scenario, "then")],
        "request": value, "response": [],
    }


def collection(module):
    return {
        "info": {
            "_postman_id": identifier(module["source"] + "-jwt"),
            "name": module["name"] + " · JWT BDD",
            "schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json",
            "description": (
                "Práctica 08 · Colección modular JWT. Derivada de la exportación "
                + module["source"] + " compartida por el equipo. Se conserva la organización por features "
                "y los cinco escenarios originales; esta copia tiene otra identidad para no sobrescribir "
                "el workspace anterior. No incluye resultados de ejecución real. "
                "Ver docs/api/POSTMAN.md. Los fixtures se cancelan, nunca se eliminan tablas o historiales."
            ),
        },
        "auth": {"type": "noauth"},
        "variable": [{"key": "bddRecovery", "value": "[]", "type": "string"}],
        "item": [{"name": feature, "item": [request(scenario) for scenario in scenarios]}
                 for feature, scenarios in module["features"].items()],
    }


def environment():
    values = {
        "baseUrl": "http://localhost:8080/api/v1",
        "chiefEmail": "jefatura@demo.pe", "volunteerEmail": "voluntario@demo.pe",
        "graduateEmail": "maria@demo.pe", "otherEmail": "diego@demo.pe",
        "password": "convocatorias", "pageSize": "5", "allowWrites": "false",
    }
    return {
        "id": identifier("environment-jwt"), "name": "Convocatorias Local · JWT BDD",
        "values": [{"key": key, "value": value, "enabled": True,
                    "type": "secret" if key == "password" else "default"} for key, value in values.items()],
        "_postman_variable_scope": "environment",
    }


def artifacts():
    result = {f"{module['file']}.postman_collection.json": collection(module) for module in COLLECTIONS}
    result["Convocatorias_JWT_local.postman_environment.json"] = environment()
    rendered = {name: json.dumps(value, ensure_ascii=False, indent=2) + "\n" for name, value in result.items()}
    rows = [
        "# Especificaciones BDD · Práctica 08",
        "",
        "Escenarios implementados. **Ejecución contra el backend real pendiente**; no son resultados PASSED.",
        "",
        "| Módulo / feature | ID | Escenario | Dado | Cuando | Entonces |",
        "|---|---|---|---|---|---|",
    ]
    for module in COLLECTIONS:
        for feature, scenarios in module["features"].items():
            for scenario in scenarios:
                rows.append(
                    f"| {module['name']} / {feature} | {scenario['id']} | {scenario['name']} "
                    f"| {scenario['given']} | `{scenario['method']} {scenario['path']}` "
                    f"| HTTP {scenario['status']}. {scenario['then']} |"
                )
    rendered["ESCENARIOS_BDD.md"] = "\n".join(rows) + "\n"
    return rendered


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="Comprobar sin sobrescribir.")
    args = parser.parse_args()
    expected = artifacts()
    mismatches = []
    if not args.check:
        OUTPUT.mkdir(parents=True, exist_ok=True)
    for name, content in expected.items():
        path = OUTPUT / name
        if args.check:
            if not path.exists() or path.read_text(encoding="utf-8") != content:
                mismatches.append(str(path.relative_to(ROOT)))
        else:
            path.write_text(content, encoding="utf-8")
    if mismatches:
        parser.error("Exportaciones desactualizadas: " + ", ".join(mismatches))
    total = sum(len(items) for module in COLLECTIONS for items in module["features"].values())
    print(f"{len(COLLECTIONS)} colecciones, {total} escenarios; " + ("verificados." if args.check else "generados."))


if __name__ == "__main__":
    main()
