"""Fail-closed unit coverage; no network, Android or credentials."""
import importlib.util
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

spec = importlib.util.spec_from_file_location("pilot", Path(__file__).with_name("faro-ci-resilience-pilot.py"))
pilot = importlib.util.module_from_spec(spec)
spec.loader.exec_module(pilot)

RESOLVE = "Could not resolve dependency\nCould not HEAD 'https://repo.maven.apache.org/maven2/a.jar'.\n"
THROTTLE = RESOLVE + "Received status code 429 from server: Too Many Requests\n"
MISSING = "Could not resolve all dependencies\nNo cached version available for offline mode."
GOOD = ("> Task :app:compileProductFirstDevKotlin UP-TO-DATE\n"
        "> Task :verifySpecBaselineFresh\n"
        "> Task :app:connectedProductFirstDevAndroidTest\nBUILD SUCCESSFUL\n")


class Recovery(unittest.TestCase):
    def test_initial_mode(self):
        self.assertEqual(pilot.initial_mode("miss"), "online")
        self.assertEqual(pilot.initial_mode("hit"), "offline")
        for value in ("", "unknown", "incompatible", None):
            with self.subTest(value=value), self.assertRaises(ValueError):
                pilot.initial_mode(value)

    def test_build_uses_verified_cache_mode(self):
        for cache in ("miss", "hit"):
            for stage in ("fixture", "apk", "utp"):
                with self.subTest(cache=cache, stage=stage), tempfile.TemporaryDirectory() as tmp:
                    with patch.object(pilot, "ROOT", Path(tmp)), patch.object(pilot.subprocess, "run") as run:
                        run.return_value.returncode = 0
                        pilot.run_build(cache, stage, [":example"])
                        self.assertEqual(run.call_count, 1)
                        self.assertEqual("--offline" in run.call_args.args[0], cache == "hit")
                        record = json.loads((Path(tmp) / "build-attempts.jsonl").read_text())
                        self.assertEqual(record["mode"], "offline" if cache == "hit" else "online")

    def test_unknown_cache_stops_before_build(self):
        with patch.object(pilot.subprocess, "run") as run:
            with self.assertRaises(ValueError):
                pilot.run_build("unknown", "fixture", [":example"])
            run.assert_not_called()

    def test_online_missing_plugin_stops_without_retry(self):
        log = ("Plugin [id: 'org.gradle.kotlin.kotlin-dsl', version: '6.7.6'] was not found; "
               "could not resolve plugin artifact")
        self.assertEqual(pilot.classify(log, "online"), "stop")
        with tempfile.TemporaryDirectory() as tmp, patch.object(pilot, "ROOT", Path(tmp)), \
                patch.object(pilot.subprocess, "run") as run, patch.object(pilot.time, "sleep") as sleep:
            def fail(*args, **kwargs):
                kwargs["stdout"].write(log)
                return type("Result", (), {"returncode": 1})()
            run.side_effect = fail
            with self.assertRaises(ValueError):
                pilot.run_build("miss", "fixture", [":example"])
            self.assertEqual(run.call_count, 1)
            sleep.assert_not_called()

    def test_cache_miss(self):
        self.assertEqual(pilot.classify(MISSING, "offline"), "cache-miss")

    def test_429(self):
        self.assertEqual(pilot.classify(THROTTLE, "online"), "429")

    def test_transport(self):
        self.assertEqual(pilot.classify(RESOLVE + "Read timed out", "online"), "transport")

    def test_stop(self):
        for log in ("random failure", "HTTP 429", THROTTLE + "AssertionError",
                    THROTTLE + "\ne: Kotlin error", THROTTLE + "\nFARO_PROTOCOL_GATE_STOP",
                    THROTTLE + "\nhash mismatch",
                    THROTTLE + "\n> Task :app:compileProductFirstDevKotlin",
                    THROTTLE + "\nINSTRUMENTATION_STATUS: test=s01",
                    THROTTLE.replace("repo.maven.apache.org", "example.org")):
            with self.subTest(log=log):
                self.assertEqual(pilot.classify(log, "online"), "stop")

    def test_budget(self):
        self.assertEqual(pilot.retry_delay(THROTTLE, "429", 1, 180), 30)
        self.assertEqual(pilot.retry_delay(THROTTLE, "429", 2, 150), 90)
        self.assertIsNone(pilot.retry_delay(THROTTLE, "429", 3, 180))
        self.assertIsNone(pilot.retry_delay(THROTTLE, "429", 2, 50))
        self.assertEqual(pilot.retry_delay(MISSING, "cache-miss", 1, 180), 0)
        self.assertIsNone(pilot.retry_delay(THROTTLE, "stop", 1, 180))

    def test_retry_after(self):
        self.assertEqual(pilot.retry_delay(THROTTLE + "Retry-After: 60\n", "429", 1, 180), 60)
        self.assertIsNone(pilot.retry_delay(THROTTLE + "Retry-After: 181\n", "429", 1, 180))
        self.assertIsNone(pilot.retry_delay(THROTTLE + "Retry-After: unknown\n", "429", 1, 180))

    def test_cache(self):
        self.assertEqual(pilot.cache_status("", "prefix-"), "miss")
        self.assertEqual(pilot.cache_status("prefix-123-1", "prefix-"), "hit")
        for key in ("other-123-1", "prefix-evil", "prefix-123"):
            with self.assertRaises(ValueError):
                pilot.cache_status(key, "prefix-")


class Manifest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.bundle = self.root / "bundle"
        self.files = {}
        for name in pilot.ROLES:
            f = self.root / name
            f.write_bytes(name.encode())
            self.files[name] = f
        self.source = "a" * 40
        self.env = {"os": "Linux"}
        self.sha = pilot.seal(self.bundle, self.files, self.source, self.env)

    def verify(self, source=None, env=None, sha=None):
        pilot.verify_bundle(self.bundle, self.files, source or self.source,
                            env or self.env, sha or self.sha)

    def test_good(self):
        self.verify()

    def test_missing_manifest(self):
        (self.bundle / "manifest.json").unlink()
        with self.assertRaises(ValueError):
            self.verify()

    def test_corrupt_manifest(self):
        p = self.bundle / "manifest.json"
        p.chmod(0o600)
        p.write_text("{}")
        with self.assertRaises(ValueError):
            self.verify()

    def test_wrong_source(self):
        with self.assertRaises(ValueError):
            self.verify(source="b" * 40)

    def test_wrong_variant(self):
        p = self.bundle / "manifest.json"
        p.chmod(0o600)
        m = json.loads(p.read_text())
        m["variant"] = "debug"
        p.write_text(json.dumps(m))
        with self.assertRaises(ValueError):
            self.verify(sha=pilot.digest(p))

    def test_wrong_environment(self):
        with self.assertRaises(ValueError):
            self.verify(env={"os": "Other"})

    def test_wrong_live_bytes(self):
        self.files["test.apk"].write_bytes(b"bad")
        with self.assertRaises(ValueError):
            self.verify()

    def test_wrong_snapshot_bytes(self):
        p = self.bundle / "app.apk"
        p.chmod(0o600)
        p.write_bytes(b"bad")
        with self.assertRaises(ValueError):
            self.verify()

    def test_extra_file(self):
        (self.bundle / "extra").write_bytes(b"bad")
        with self.assertRaises(ValueError):
            self.verify()


class TaskEvidence(unittest.TestCase):
    def test_good(self):
        pilot.verify_tasks(GOOD)

    def test_rebuild_or_cache_restore(self):
        for status in ("", " FROM-CACHE"):
            with self.assertRaises(ValueError):
                pilot.verify_tasks(GOOD.replace(" UP-TO-DATE", status))

    def test_missing_instrumentation(self):
        with self.assertRaises(ValueError):
            pilot.verify_tasks(GOOD.replace("> Task :app:connectedProductFirstDevAndroidTest\n", ""))

    def test_resolution(self):
        with self.assertRaises(ValueError):
            pilot.verify_tasks(GOOD + "\nDownloading https://example.org/file")


if __name__ == "__main__":
    unittest.main()
