"""Verify evidence export and failure semantics without needing Docker or a token."""

import json
import io
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import Mock, patch
import urllib.error

import ci_sonar


class SonarEvidenceTest(unittest.TestCase):
    def test_jenkins_provenance_is_not_reported_as_github_or_ephemeral(self):
        with patch.dict(os.environ, {
            "CI_PROVIDER": "jenkins", "GIT_COMMIT": "jenkins-commit",
            "BUILD_URL": "http://localhost:8090/job/backend/1/",
        }, clear=True):
            context = ci_sonar.analysis_context()
        self.assertEqual("jenkins-commit", context["commit"])
        self.assertEqual("jenkins", context["provider"])
        self.assertFalse(context["ephemeral"])
        self.assertIn("/job/backend/1/", context["run"])

    def test_password_always_meets_server_policy_even_with_uniform_random_data(self):
        with patch.object(ci_sonar.secrets, "token_urlsafe", return_value="x" * 43):
            password = ci_sonar.temporary_password()
        self.assertGreaterEqual(len(password), 12)
        for pattern in ("[A-Z]", "[a-z]", "[0-9]", "[^a-zA-Z0-9]"):
            self.assertRegex(password, pattern)

    def test_http_error_identifies_endpoint_without_exposing_credentials(self):
        error = urllib.error.HTTPError(
            "http://localhost/api/users/change_password", 400, "",
            {}, io.BytesIO(b'{"result":"sensitive-password"}'),
        )
        with patch.object(ci_sonar.urllib.request, "urlopen", side_effect=error):
            with self.assertRaises(OSError) as raised:
                ci_sonar.Sonar("http://localhost", password="secret").request(
                    "/api/users/change_password", {"password": "sensitive-password"},
                )
        self.assertEqual("/api/users/change_password: HTTP 400", str(raised.exception))

    def test_token_uses_basic_auth_accepted_by_sonarqube_9_and_newer(self):
        # SonarQube 9.9 LTS answers 401 to "Bearer"; token-as-user works on 9.9 and 25.x.
        authorization = ci_sonar.Sonar("http://localhost", token="squ_example").authorization
        self.assertEqual("Basic c3F1X2V4YW1wbGU6", authorization)
        self.assertNotIn("Bearer", authorization)
        admin = ci_sonar.Sonar("http://localhost", password="secret").authorization
        self.assertEqual("Basic YWRtaW46c2VjcmV0", admin)

    def test_startup_tolerates_reset_and_starting_status(self):
        client = Mock()
        client.request.side_effect = [
            ConnectionResetError("Connection reset by peer"),
            {"status": "STARTING"},
            {"status": "UP"},
        ]
        with patch.object(ci_sonar.time, "sleep") as sleep:
            self.assertEqual("UP", ci_sonar.wait_for_server(client)["status"])
        self.assertEqual(2, sleep.call_count)

    def test_startup_has_a_finite_deadline(self):
        client = Mock()
        client.request.side_effect = ConnectionRefusedError()
        with patch.object(ci_sonar.time, "monotonic", side_effect=[0, 300]), \
                patch.object(ci_sonar.time, "sleep"), \
                self.assertRaisesRegex(ValueError, "300 segundos"):
            ci_sonar.wait_for_server(client)

    def test_properties_preserve_equals_in_value(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "sonar.properties"
            path.write_text("# Comment\n\nkey=value=extra\n", encoding="utf-8")
            self.assertEqual({"key": "value=extra"}, ci_sonar.properties(path))

    def test_versioned_config_covers_backend_and_frontend_without_tokens(self):
        config = ci_sonar.properties(Path(__file__).resolve().parents[1] / "sonar-project.properties")
        self.assertNotIn("sonar.token", config)
        self.assertNotIn("sonar.login", config)
        self.assertEqual(
            ["backend/src/main/java", "frontend/src"], config["sonar.sources"].split(","),
        )
        self.assertEqual(
            ["backend/src/test/java", "frontend/src"], config["sonar.tests"].split(","),
        )
        self.assertEqual(
            ["backend/src/test/java/**", "frontend/src/**/*.test.ts",
             "frontend/src/**/*.test.tsx", "frontend/src/test/**"],
            config["sonar.test.inclusions"].split(","),
        )
        self.assertEqual(
            "frontend/coverage/lcov.info", config["sonar.javascript.lcov.reportPaths"],
        )
        self.assertEqual(
            "frontend/tsconfig.sonar.json", config["sonar.typescript.tsconfigPaths"],
        )
        self.assertEqual(
            ["**/node_modules/**", "**/dist/**", "**/coverage/**"],
            config["sonar.exclusions"].split(","),
        )
        self.assertEqual("true", config["sonar.qualitygate.wait"])
        for key in ("sonar.sources", "sonar.tests", "sonar.java.binaries",
                     "sonar.java.test.binaries", "sonar.coverage.jacoco.xmlReportPaths",
                     "sonar.javascript.lcov.reportPaths", "sonar.typescript.tsconfigPaths"):
            for path in config[key].split(","):
                self.assertFalse(Path(path).is_absolute())

    def test_jenkins_generates_frontend_coverage_and_publishes_reports_and_build(self):
        text = (Path(__file__).resolve().parents[1] / "Jenkinsfile").read_text()
        for marker in (
            "npm('ci --include=dev", "@vitest/coverage-v8@4.1.12",
            "npm('run check')", "npm('run test -- --coverage", "npm('run build')",
            "--coverage.reporter=lcov", "--coverage.include=\"src/**/*.{ts,tsx}\"",
            "--coverage.exclude=\"src/**/*.test.{ts,tsx}\"",
            "--coverage.exclude=\"src/test/**\"",
            "--reporter=junit", "--outputFile=coverage/junit.xml",
            "junit testResults: 'frontend/coverage/junit.xml'",
            "fileExists('frontend/coverage/lcov.info')",
            "archiveArtifacts artifacts: 'frontend/dist/**'",
            "'backend/target', 'frontend/dist', 'frontend/coverage'",
            "frontend/coverage/**",
        ):
            with self.subTest(marker=marker):
                self.assertIn(marker, text)
        package = json.loads(
            (Path(__file__).resolve().parents[1] / "frontend/package.json").read_text(),
        )
        self.assertIn(
            "@vitest/coverage-v8@" + package["devDependencies"]["vitest"], text,
        )

    def test_actions_sonar_waits_for_both_jobs_and_downloads_both_reports(self):
        workflow = (Path(__file__).resolve().parents[1] / ".github/workflows/ci.yml").read_text()
        sonar = workflow.split("\n  sonar:", 1)[1].split("\n  frontend:", 1)[0]
        for marker in (
            "needs: [backend, frontend]", "name: backend-sonar-input",
            "path: backend/target", "name: frontend-sonar-input",
            "path: frontend/coverage", "name: fullstack-sonarqube",
        ):
            with self.subTest(marker=marker):
                self.assertIn(marker, sonar)
        frontend = workflow.split("\n  frontend:", 1)[1].split("\n  funcionales:", 1)[0]
        for marker in (
            "@vitest/coverage-v8@4.1.12", "--coverage.reporter=lcov",
            "--coverage.include=\"src/**/*.{ts,tsx}\"", "--reporter=junit",
            "name: frontend-sonar-input", "path: frontend/coverage/lcov.info",
            "if-no-files-found: error", "npm run check", "npm run build",
        ):
            with self.subTest(marker=marker):
                self.assertIn(marker, frontend)

    def test_fullstack_scan_rejects_missing_or_empty_frontend_coverage(self):
        with tempfile.TemporaryDirectory() as directory:
            backend = Path(directory) / "jacoco.xml"
            frontend = Path(directory) / "lcov.info"
            backend.write_text("<report/>")
            config = {
                "sonar.coverage.jacoco.xmlReportPaths": str(backend),
                "sonar.javascript.lcov.reportPaths": str(frontend),
            }
            with patch.object(ci_sonar, "properties", return_value=config):
                with self.assertRaisesRegex(ValueError, "LCOV del frontend"):
                    ci_sonar.verify_coverage_inputs()
                frontend.touch()
                with self.assertRaisesRegex(ValueError, "LCOV del frontend"):
                    ci_sonar.verify_coverage_inputs()
                frontend.write_text("SF:src/api.ts\nend_of_record\n")
                ci_sonar.verify_coverage_inputs()
                backend.unlink()
                with self.assertRaisesRegex(ValueError, "JaCoCo del backend"):
                    ci_sonar.verify_coverage_inputs()

    def test_exports_all_pages(self):
        client = Mock()
        client.request.side_effect = [
            {"paging": {"total": 3}, "issues": [{"key": "a"}, {"key": "b"}]},
            {"paging": {"total": 3}, "issues": [{"key": "c"}]},
        ]
        issues = ci_sonar.all_pages(client, "/api/issues/search?componentKeys=test", "issues")
        self.assertEqual(3, len(issues))
        self.assertTrue(client.request.call_args.args[0].endswith("&ps=500&p=2"))

    def test_empty_report_is_valid_but_missing_total_is_not(self):
        client = Mock()
        client.request.return_value = {"paging": {"total": 0}, "hotspots": []}
        self.assertEqual([], ci_sonar.all_pages(client, "/search?project=test", "hotspots"))
        client.request.return_value = {"issues": []}
        with self.assertRaisesRegex(ValueError, "total"):
            ci_sonar.all_pages(client, "/search?project=test", "issues")

    def test_truncated_issue_report_fails(self):
        client = Mock()
        client.request.return_value = {"paging": {"total": 2}, "issues": []}
        with self.assertRaisesRegex(ValueError, "incompleta"):
            ci_sonar.all_pages(client, "/search?project=test", "issues")

    def test_gate_must_be_ok_and_processing_successful(self):
        success = {"task": {"status": "SUCCESS"}}
        ci_sonar.verify_gate(success, {"projectStatus": {"status": "OK"}})
        for status in ("ERROR", "NONE"):
            with self.subTest(status=status), self.assertRaises(ValueError):
                ci_sonar.verify_gate(success, {"projectStatus": {"status": status}})
        with self.assertRaises(ValueError):
            ci_sonar.verify_gate({"task": {"status": "FAILED"}}, {"projectStatus": {"status": "OK"}})

    def test_rejected_gate_still_exports_issues_and_exact_analysis(self):
        self.check_collect("ERROR", "success", "Quality Gate rechazado")

    def test_scanner_failure_cannot_be_hidden_by_a_green_gate(self):
        self.check_collect("OK", "failure", "scanner fallo")

    def test_collect_requires_imported_coverage(self):
        self.check_collect("OK", "success", "No hay cobertura", measures=[])

    def test_success_exports_provenance_and_safe_csv(self):
        self.check_collect("OK", "success", None)

    def check_collect(self, gate_status, scanner_status, error, measures=None):
        with tempfile.TemporaryDirectory() as directory:
            evidence = Path(directory) / "evidence"
            task = Path(directory) / "report-task.txt"
            task.write_text("ceTaskId=task-123\n", encoding="utf-8")
            client = Mock()
            client.request.side_effect = [
                {"task": {"status": "SUCCESS", "analysisId": "analysis-123"}},
                {"projectStatus": {"status": gate_status, "conditions": []}},
                {"component": {"measures": (
                    [{"metric": "coverage", "value": "85.0"}] if measures is None else measures
                )}},
                {"paging": {"total": 1}, "issues": [{
                    "key": "issue-123", "type": "CODE_SMELL", "message": "=unsafe()",
                }]},
                {"paging": {"total": 0}, "hotspots": []},
            ]
            environment = {
                "CI_PROVIDER": "github",
                "SONAR_HOST_URL": "http://localhost:9000", "SONAR_TOKEN": "test-token",
                "GITHUB_SHA": "abc123", "GITHUB_RUN_ID": "1",
                "GITHUB_SERVER_URL": "https://github.com", "GITHUB_REPOSITORY": "owner/repo",
                "SCANNER_OUTCOME": scanner_status,
            }
            with patch.object(ci_sonar, "EVIDENCE", evidence), \
                    patch.object(ci_sonar, "TASK_FILE", task), \
                    patch.object(ci_sonar, "Sonar", return_value=client), \
                    patch.dict(os.environ, environment), patch("builtins.print"):
                if error:
                    with self.assertRaisesRegex(ValueError, error):
                        ci_sonar.collect()
                else:
                    ci_sonar.collect()
            gate_call = client.request.call_args_list[1].args[0]
            self.assertIn("analysisId=analysis-123", gate_call)
            self.assertEqual(1, json.loads((evidence / "issues.json").read_text())["total"])
            self.assertEqual("abc123", json.loads((evidence / "provenance.json").read_text())["commit"])
            self.assertIn("'=unsafe()", (evidence / "issues.csv").read_text(encoding="utf-8-sig"))
            self.assertNotIn("test-token", "".join(path.read_text(encoding="utf-8-sig") for path in evidence.iterdir()))


if __name__ == "__main__":
    unittest.main()
