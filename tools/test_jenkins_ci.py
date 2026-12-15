"""Isolation, lifecycle and evidence contracts; no Docker/Jenkins needed."""

import json
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import Mock, patch

import jenkins_ci as ci


class JenkinsHelpersTest(unittest.TestCase):
    def test_api_fixtures_refuse_unowned_database_before_any_write(self):
        with patch.object(ci, "verify_database_url", side_effect=ValueError("unowned")), \
                patch.object(ci, "docker") as docker:
            with self.assertRaisesRegex(ValueError, "unowned"):
                ci.prepare_api_database({"database": "personal", "role": "api"})
            docker.assert_not_called()

    def test_api_fixtures_only_fill_null_targets_on_api_database(self):
        with self.environment(), patch.object(ci, "verify_database_url") as verify, \
                patch.object(ci, "docker") as docker:
            ci.prepare_api_database({"database": "isolated", "role": "api"})
            verify.assert_called_once_with("isolated", "api")
            command = docker.call_args.args
            self.assertEqual(("exec", ci.container_name("api")), command[:2])
            self.assertIn("ON_ERROR_STOP=1", command)
            self.assertIn("WHERE hours IS NULL", command[-1])
            self.assertNotIn("DELETE", command[-1])
            self.assertNotIn("updated_at", command[-1])

    def environment(self):
        return patch.dict(os.environ, {"BUILD_URL": "http://jenkins/job/ci/1/"})

    def test_names_require_identity_and_valid_roles(self):
        with patch.dict(os.environ, {}, clear=True), self.assertRaises(ValueError):
            ci.container_name()
        with self.environment():
            self.assertRegex(ci.container_name(), r"^convocatorias-ci-[a-f0-9]{16}$")
            self.assertEqual(ci.container_name() + "-e2e", ci.container_name("e2e"))
            with self.assertRaises(ValueError):
                ci.container_name("../other")

    def test_database_mapping_is_exclusive_loopback(self):
        self.assertEqual("jdbc:postgresql://127.0.0.1:55433/convocatorias",
                         ci.database_url("127.0.0.1:55433\n"))
        for value in ("0.0.0.0:5432", "[::]:5432", "127.0.0.1:0",
                      "127.0.0.1:70000", "127.0.0.1:5432\n0.0.0.0:5432"):
            with self.subTest(value=value), self.assertRaises(ValueError):
                ci.database_url(value)

    def test_database_is_labelled_and_has_no_personal_volume(self):
        result = Mock(returncode=0, stdout="127.0.0.1:55433\n")
        with self.environment(), patch.object(ci, "docker", return_value=result) as docker:
            ci.db_start("api")
        args = docker.call_args_list[0].args
        self.assertIn("--rm", args)
        self.assertIn("127.0.0.1::5432", args)
        self.assertIn("--label", args)
        self.assertNotIn("--volume", args)

    def test_docker_does_not_use_a_shell(self):
        with patch.object(ci.subprocess, "run", return_value=Mock(returncode=0)) as run:
            ci.docker("info")
        self.assertEqual(["docker", "info"], run.call_args.args[0])
        self.assertNotIn("shell", run.call_args.kwargs)

    def test_cleanup_refuses_other_build_and_attempts_remaining_roles(self):
        inspected = Mock(returncode=0, stdout=json.dumps([
            {"Config": {"Labels": {ci.OWNER_LABEL: "other"}}}]))
        with self.environment(), patch.object(ci, "docker", return_value=inspected) as docker:
            with self.assertRaisesRegex(ValueError, "ajeno"):
                ci.db_stop()
        self.assertEqual(len(ci.ROLES), docker.call_count)
        self.assertFalse([c for c in docker.call_args_list if c.args[0] == "rm"])

    def test_cleanup_removes_only_owned_containers(self):
        with self.environment():
            inspected = Mock(returncode=0, stdout=json.dumps([
                {"Config": {"Labels": {ci.OWNER_LABEL: ci.owner()}}}]))
            with patch.object(ci, "docker", return_value=inspected) as docker:
                ci.db_stop()
            removed = [c.args[-1] for c in docker.call_args_list if c.args[0] == "rm"]
            self.assertEqual([ci.container_name(role) for role in ci.ROLES], removed)

    def test_local_but_unowned_database_is_rejected(self):
        with self.environment():
            inspected = Mock(stdout=json.dumps([
                {"Config": {"Labels": {ci.OWNER_LABEL: ci.owner()}}}]))
            port = Mock(stdout="127.0.0.1:55433\n")
            with patch.object(ci, "docker", side_effect=[inspected, port]):
                with self.assertRaisesRegex(ValueError, "no coincide"):
                    ci.verify_database_url("jdbc:postgresql://127.0.0.1:5433/convocatorias")

    def test_readiness_has_a_deadline(self):
        process = Mock()
        process.poll.return_value = None
        with patch.object(ci.time, "monotonic", side_effect=[0, 10]), \
                patch.object(ci.urllib.request, "urlopen", side_effect=OSError):
            with self.assertRaisesRegex(ValueError, "10 segundos"):
                ci.wait_ready(process, "http://127.0.0.1:1", 10, "API", lambda r: True)

    def test_report_rejects_missing_empty_skipped_and_failed_runs(self):
        with tempfile.TemporaryDirectory() as root:
            report = Path(root, "report.xml")
            with patch.object(ci, "BROWSER_REPORT", report):
                with self.assertRaises(ValueError):
                    ci.verify_browser_report()
                for attributes in ('tests="0"', 'tests="8" skipped="8"',
                                   'tests="8" failures="1"', 'tests="8" errors="1"'):
                    report.write_text(f"<testsuite {attributes}/>")
                    with self.subTest(attributes=attributes), self.assertRaises(ValueError):
                        ci.verify_browser_report()
                report.write_text('<testsuite tests="8" skipped="0" failures="0" errors="0"/>')
                self.assertEqual(8, ci.verify_browser_report())

    def test_api_requires_all_four_nonempty_passing_xml_reports(self):
        with tempfile.TemporaryDirectory() as root:
            directory = Path(root)
            with self.assertRaises(ValueError):
                ci.verify_api_reports(directory)
            for name in ci.COLLECTIONS:
                (directory / f"{name.lower()}.xml").write_text(
                    '<testsuites><testsuite><testcase name="assertion"/></testsuite></testsuites>')
            ci.verify_api_reports(directory)
            for body in ("", "<testcase><skipped/></testcase>",
                         "<testcase><failure/></testcase>", "<testcase><error/></testcase>"):
                (directory / "operaciones.xml").write_text(f"<testsuites>{body}</testsuites>")
                with self.subTest(body=body), self.assertRaises(ValueError):
                    ci.verify_api_reports(directory)

    def test_cleanup_does_not_hide_inspection_errors(self):
        result = Mock(returncode=1, stderr="permission denied")
        with patch.object(ci, "docker", return_value=result):
            with self.assertRaisesRegex(ValueError, "comprobar"):
                ci.remove_owned_container("owned")

    def test_application_always_stops_processes_and_database(self):
        api, web = Mock(), Mock()
        api.poll.return_value = web.poll.return_value = None
        with tempfile.TemporaryDirectory() as root, self.environment(), \
                patch.object(ci, "EVIDENCE", Path(root)), \
                patch.object(ci, "single_jar", return_value=Path("/tmp/test.jar")), \
                patch.object(ci, "free_port", side_effect=[41001, 41002]), \
                patch.object(ci, "db_start", return_value="isolated") as start, \
                patch.object(ci, "verify_database_url") as verify, \
                patch.object(ci, "wait_ready"), \
                patch.object(ci.subprocess, "Popen", side_effect=[api, web]) as popen, \
                patch.object(ci, "remove_owned_container") as remove:
            with self.assertRaisesRegex(ValueError, "test failed"):
                with ci.application("e2e", frontend=True) as runtime:
                    self.assertEqual("http://127.0.0.1:41001", runtime["api"])
                    self.assertEqual("http://127.0.0.1:41002", runtime["web"])
                    raise ValueError("test failed")
            start.assert_called_once_with("e2e")
            verify.assert_called_once_with("isolated", "e2e")
            self.assertIn("--server.address=127.0.0.1", popen.call_args_list[0].args[0])
            self.assertEqual(runtime["api"],
                             popen.call_args_list[1].kwargs["env"]["API_PROXY_TARGET"])
            api.terminate.assert_called_once()
            web.terminate.assert_called_once()
            remove.assert_called_once_with(ci.container_name("e2e"))

    def test_cleanup_continues_if_stopping_one_process_fails(self):
        api, web = Mock(), Mock()
        api.poll.return_value = web.poll.return_value = None
        with tempfile.TemporaryDirectory() as root, self.environment(), \
                patch.object(ci, "EVIDENCE", Path(root)), \
                patch.object(ci, "single_jar", return_value=Path("test.jar")), \
                patch.object(ci, "db_start", return_value="isolated"), \
                patch.object(ci, "verify_database_url"), patch.object(ci, "wait_ready"), \
                patch.object(ci.subprocess, "Popen", side_effect=[api, web]), \
                patch.object(ci, "stop", side_effect=[OSError("cannot stop"), None]) as stop, \
                patch.object(ci, "remove_owned_container") as remove:
            with self.assertRaisesRegex(ValueError, "Limpieza incompleta"):
                with ci.application("e2e", frontend=True):
                    pass
            self.assertEqual(2, stop.call_count)
            remove.assert_called_once()

    def test_failed_database_start_is_also_cleaned(self):
        with self.environment(), patch.object(ci, "single_jar", return_value=Path("test.jar")), \
                patch.object(ci, "db_start", side_effect=ValueError("not ready")), \
                patch.object(ci, "remove_owned_container") as remove:
            with self.assertRaisesRegex(ValueError, "not ready"):
                with ci.application("api"):
                    pass
            remove.assert_called_once()

    def test_main_pipeline_has_all_checks_without_deployment(self):
        text = (ci.ROOT / "Jenkinsfile").read_text()
        for marker in ("checkout scm", "isUnix()", "-Pquality verify", "junit testResults:",
                       "archiveArtifacts", "sonarqube-token", "pollSCM(", "ci('e2e')",
                       "ci('api-tests')", "ci('performance-test')", "ci('security-test')"):
            self.assertIn(marker, text)
        self.assertLess(text.index("stage('Selenium')"), text.index("stage('SonarQube"))
        self.assertIn("backend/target/e2e-reports/", text)
        self.assertNotIn("app-start", text)
        self.assertNotIn("docker push", text)
        self.assertNotIn("compose.deploy", text)
        self.assertNotIn("-Dsonar.token=", text)


if __name__ == "__main__":
    unittest.main()
