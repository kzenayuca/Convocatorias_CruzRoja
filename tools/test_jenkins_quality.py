"""Negative checks for the performance/security gates, without claiming real scans."""

import csv
from contextlib import nullcontext
import json
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import xml.etree.ElementTree as ElementTree

from jenkins_performance import evaluate
import jenkins_performance as performance
from jenkins_security import check_report, local_origin, plan_for, run
from jenkins_ci import ROOT


class QualityGatesTest(unittest.TestCase):
    def test_jmeter_report_parent_exists_on_a_clean_workspace(self):
        with tempfile.TemporaryDirectory() as root, \
                patch.object(performance, "TARGET", Path(root) / "performance"), \
                patch.object(performance, "jmeter_executable", return_value=Path("/jmeter")), \
                patch.object(performance, "application", return_value=nullcontext(
                    {"api": "http://127.0.0.1:41000"})), \
                patch.object(performance, "evaluate"):
            def launch(arguments, **kwargs):
                report = Path(arguments[arguments.index("-o") + 1])
                self.assertTrue(report.parent.is_dir())
                self.assertFalse(report.exists())
            with patch.object(performance.subprocess, "run", side_effect=launch) as process:
                performance.run()
                self.assertEqual(2, process.call_count)

    def test_health_uses_contains_regex_instead_of_whole_body_match(self):
        plan = ElementTree.parse(ROOT / "performance/jmeter/health-load-test.jmx")
        assertion = plan.find(".//ResponseAssertion[@testname='Service must be UP']")
        # JMeter CONTAINS=2; MATCH=1 wrongly rejects the braces of a valid JSON object.
        self.assertEqual("2", assertion.find("intProp[@name='Assertion.test_type']").text)

    def test_journey_compiles_before_measured_threads_and_has_four_operations(self):
        plan = ElementTree.parse(ROOT / "performance/jmeter/journey.jmx")
        self.assertIsNotNone(plan.find(".//SetupThreadGroup"))
        parameters = [element.text for element in plan.findall(".//stringProp[@name='parameters']")]
        self.assertEqual(["warmup", "login", "list", "detail", "hours"], parameters)

    def test_performance_rejects_missing_failed_and_slow_samples(self):
        thresholds = {"maxErrorRate": 0, "p95Milliseconds": 100}
        with tempfile.TemporaryDirectory() as root:
            file = Path(root, "result.jtl")
            for rows in ([], [["Login", "true", "500"]], [["Login", "false", "1"]]):
                with file.open("w", newline="") as output:
                    writer = csv.writer(output)
                    writer.writerow(["label", "success", "elapsed"])
                    writer.writerows(rows)
                with self.subTest(rows=rows), self.assertRaises(ValueError):
                    evaluate(file, {"Login": 1}, thresholds)
            file.write_text("label,success,elapsed\nLogin,true,10\n")
            self.assertEqual(10, evaluate(file, {"Login": 1}, thresholds)["Login"]["p95Milliseconds"])

    def test_zap_rejects_non_build_origins(self):
        for url in ("http://example.com", "http://localhost:8080",
                    "http://127.0.0.1:99999", "http://127.0.0.1:8080@evil.test"):
            with self.subTest(url=url), self.assertRaises(ValueError):
                local_origin(url)

    def test_zap_reports_missing_installation_at_its_own_stage(self):
        with patch.dict(os.environ, {}, clear=True), self.assertRaisesRegex(ValueError, "ZAP_HOME"):
            run()

    def test_zap_injects_auth_only_into_owned_api_and_imports_openapi(self):
        policy = {"spiderMinutes": 1, "activeScanMinutes": 2}
        plan = plan_for("http://127.0.0.1:41001", "http://127.0.0.1:41002",
                        "test-token", Path("/tmp/reports"), policy)
        jobs = plan["jobs"]
        self.assertEqual("replacer", jobs[0]["type"])
        self.assertIn("41001", jobs[0]["rules"][0]["url"])
        self.assertNotIn("41002", jobs[0]["rules"][0]["url"])
        self.assertEqual(200, jobs[1]["requests"][0]["responseCode"])
        self.assertTrue(any(job["type"] == "openapi" for job in jobs))
        self.assertTrue(any(job["type"] == "activeScan" for job in jobs))
        self.assertTrue(plan["env"]["parameters"]["failOnWarning"])

    def test_zap_spider_uses_a_web_only_context_and_scans_keep_the_api(self):
        policy = {"spiderMinutes": 1, "activeScanMinutes": 2}
        plan = plan_for("http://127.0.0.1:41001", "http://127.0.0.1:41002",
                        "test-token", Path("/tmp/reports"), policy)
        contexts = {item["name"]: item["urls"] for item in plan["env"]["contexts"]}
        jobs = {job["type"]: job for job in plan["jobs"]}
        # The protected API root answers 401: spidering it would be a plan warning.
        self.assertEqual(["http://127.0.0.1:41002"],
                         contexts[jobs["spider"]["parameters"]["context"]])
        for scan in ("openapi", "activeScan"):
            self.assertIn("http://127.0.0.1:41001",
                          contexts[jobs[scan]["parameters"]["context"]])

    def test_zap_rejects_empty_reports_and_high_alerts(self):
        with tempfile.TemporaryDirectory() as root:
            file = Path(root, "report.json")
            for data in ({}, {"site": []}, {"site": [{"alerts": [{"riskcode": "3"}]}]}):
                file.write_text(json.dumps(data))
                with self.subTest(data=data), self.assertRaises(ValueError):
                    check_report(file, 3)
            file.write_text(json.dumps({"site": [{"alerts": [{"riskcode": "2"}]}]}))
            self.assertEqual(1, check_report(file, 3))


if __name__ == "__main__":
    unittest.main()
