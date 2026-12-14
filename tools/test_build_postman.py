import json
import re
import unittest

import build_postman
from postman.scenarios import COLLECTIONS


class PostmanExportsTest(unittest.TestCase):
    def test_generated_files_are_reproducible(self):
        for name, content in build_postman.artifacts().items():
            with self.subTest(file=name):
                self.assertEqual(content, (build_postman.OUTPUT / name).read_text(encoding="utf-8"))

    def test_all_features_have_successful_and_rejected_behaviors(self):
        for module in COLLECTIONS:
            for feature, scenarios in module["features"].items():
                with self.subTest(module=module["name"], feature=feature):
                    self.assertTrue(any(item["status"] == 200 for item in scenarios))
                    self.assertTrue(any(item["status"] >= 400 for item in scenarios))

    def test_scenarios_match_real_openapi_methods_and_paths(self):
        routes = set()
        path = None
        for line in (build_postman.ROOT / "docs/api/convocatorias.openapi.yaml").read_text(encoding="utf-8").splitlines():
            if re.match(r"^  /api/v1/[^:]+:$", line):
                path = line.strip()[:-1]
            elif path and re.match(r"^    (get|post|put|delete|patch):$", line):
                routes.add((line.strip()[:-1].upper(), re.sub(r"\{[^}]+\}", "{}", path)))
        self.assertGreater(len(routes), 70)
        for module in COLLECTIONS:
            for scenarios in module["features"].values():
                for scenario in scenarios:
                    path = "/api/v1" + scenario["path"].split("?")[0]
                    path = re.sub(r"\{\{[^}]+\}\}", "{}", path)
                    with self.subTest(scenario=scenario["id"]):
                        self.assertIn((scenario["method"], path), routes)

    def test_each_check_has_an_implementation_and_ids_are_unique(self):
        implemented = set(re.findall(r"case '(\w+)':", (build_postman.SOURCE / "then.js").read_text(encoding="utf-8")))
        seen = set()
        for module in COLLECTIONS:
            names = set()
            for scenarios in module["features"].values():
                for scenario in scenarios:
                    self.assertNotIn(scenario["id"], seen)
                    self.assertNotIn(scenario["name"], names)
                    seen.add(scenario["id"])
                    names.add(scenario["name"])
                    self.assertLessEqual(set(scenario.get("checks", [])), implemented)
                    if scenario.get("fixture") or scenario.get("notice"):
                        self.assertTrue(scenario["writes"])
                    if scenario["method"] != "GET" and not scenario["path"].startswith("/auth/"):
                        self.assertTrue(scenario.get("writes"))

    def test_new_identity_preserves_old_collections_and_original_scenarios(self):
        names = set()
        for module in COLLECTIONS:
            collection = build_postman.collection(module)
            self.assertNotEqual(module["source"], collection["info"]["_postman_id"])
            for feature in collection["item"]:
                for request in feature["item"]:
                    names.add(request["name"])
                    self.assertTrue(request["protocolProfileBehavior"]["disableCookies"])
                    self.assertIn("ejecución contra backend real pendiente", request["request"]["description"])
        self.assertLessEqual({
            "iniciar sesión con credenciales válidas",
            "rechazar el inicio de sesión con contraseña incorrecta",
            "Un voluntario no puede consultar los datos personales de las cuentas.",
            "Jefatura consulta las metas de horas",
            "voluntario no tenga permiso para consultar las metas institucionales.",
        }, names)

    def test_environment_blocks_writes_and_does_not_export_tokens(self):
        environment = build_postman.environment()
        values = {entry["key"]: entry["value"] for entry in environment["values"]}
        self.assertEqual("false", values["allowWrites"])
        self.assertEqual("convocatorias", values["password"])  # Contraseña pública del demo.
        self.assertFalse(any("token" in key.lower() for key in values))
        self.assertNotIn("JWT_SECRET", values)

    def test_seven_original_pending_scenarios_are_present(self):
        scenarios = {
            scenario["id"]: scenario for module in COLLECTIONS
            for entries in module["features"].values() for scenario in entries
        }
        self.assertEqual("/profile/phone", scenarios["M08"]["path"])
        for identifier in ["A03", "A04", "A05", "A06", "A07", "A08"]:
            self.assertIn(identifier, scenarios)

    def test_raw_bodies_are_json_and_no_fixed_resource_ids_are_used(self):
        for module in COLLECTIONS:
            encoded = json.dumps(module)
            for resource in re.findall(r'"/(?:callouts|users|enrollments|notifications|justifications)/([^"/]+)', encoded):
                self.assertFalse(re.fullmatch(r"[a-f0-9-]{36}", resource))
            for scenarios in module["features"].values():
                for scenario in scenarios:
                    request = build_postman.request(scenario)
                    self.assertEqual(["prerequest", "test"], [event["listen"] for event in request["event"]])
                    if "body" in request["request"]:
                        self.assertEqual("{{requestBody}}", request["request"]["body"]["raw"])


if __name__ == "__main__":
    unittest.main()
