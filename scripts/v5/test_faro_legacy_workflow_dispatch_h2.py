#!/usr/bin/env python3
"""Verify exact legacy workflow dispatch without weakening each old preflight."""
import argparse
import re
import subprocess
import sys
import unittest
from pathlib import Path
from xml.etree import ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
TARGETS = ["faro-v5-w06-sql16-material-wal-restore.yml","faro-v5-w06-sql16-authenticated-wal-restore.yml","faro-v5-w06-sql16-pinned-host.yml","faro-v5-s4-w05-a3a1c3b1-v13-sql16-staged-replay.yml","faro-v5-w06-dev-undo-full-stage.yml","faro-v5-w06-sql16-crash-recovery.yml","faro-v5-w06-dev-undo-authenticated-stage.yml","faro-v5-w06-sql16-root-witness.yml","faro-v5-w06-sql16-restore.yml","faro-v5-w06-sql16-final-authorization.yml","faro-v5-w06-dev-final-finance-revoke.yml","faro-v5-w06-dev-matrix-intake.yml","faro-v5-w07-paid-cash.yml"]

def unit_of(source: str) -> str:
    m = re.search(r"(?m)^[ \t]*unit=(S4_[A-Z0-9_]+)$", source)
    if not m:
        raise AssertionError("missing exact historical unit marker")
    return m.group(1)

def condition(unit: str) -> str:
    return "contains(github.event.head_commit.message, 'FARO-UNIT:" + unit + "')"

def is_routed(source: str, unit: str) -> bool:
    pattern = r"(?m)^jobs:\n  [A-Za-z0-9_-]+:\n    if: " + re.escape(condition(unit)) + r"\n    runs-on:"
    return re.search(pattern, source) is not None

class LegacyDispatchTests(unittest.TestCase):
    def test_each_legacy_job_has_exact_unit_and_original_preflight(self):
        self.assertEqual(len(TARGETS), 13)
        for name in TARGETS:
            with self.subTest(name=name):
                source = (ROOT / ".github/workflows" / name).read_text(encoding="utf-8")
                self.assertTrue(is_routed(source, unit_of(source)))
                self.assertIn("faro-protocol-gate.py --mode preflight", source)
                self.assertIn("git show", source)

    def test_wrong_unit_does_not_route_a_different_historical_job(self):
        units = [unit_of((ROOT / ".github/workflows" / n).read_text(encoding="utf-8")) for n in TARGETS]
        self.assertEqual(len(set(units)), len(units))
        for i, unit in enumerate(units):
            with self.subTest(unit=unit):
                self.assertIn("FARO-UNIT:" + unit, "Maintenance\nFARO-UNIT:" + unit)
                for j, other in enumerate(units):
                    if i != j:
                        self.assertNotIn("FARO-UNIT:" + unit, "Maintenance\nFARO-UNIT:" + other)

    def test_exact_diff_only_adds_one_job_level_condition(self):
        for name in TARGETS:
            with self.subTest(name=name):
                route = ".github/workflows/" + name
                prior = subprocess.run(["git", "show", "HEAD^:" + route], cwd=ROOT,
                                       capture_output=True, text=True, check=True).stdout
                unit = unit_of(prior)
                m = re.search(r"(?m)^jobs:\n  [A-Za-z0-9_-]+:\n    runs-on:", prior)
                self.assertIsNotNone(m)
                before = m.group(0)
                after = before.replace("    runs-on:", "    if: " + condition(unit) + "\n    runs-on:")
                actual = (ROOT / route).read_text(encoding="utf-8")
                self.assertEqual(actual, prior.replace(before, after, 1))

    def test_modified_or_missing_job_guard_is_rejected(self):
        source = (ROOT / ".github/workflows" / TARGETS[0]).read_text(encoding="utf-8")
        unit = unit_of(source)
        self.assertTrue(is_routed(source, unit))
        self.assertFalse(is_routed(source.replace("    if: " + condition(unit) + "\n", "", 1), unit))
        self.assertFalse(is_routed(source.replace(condition(unit), "always()", 1), unit))

    def test_global_protocol_guard_remains_separate_and_fail_closed(self):
        source = (ROOT / ".github/workflows/faro-v5-protocol-guard.yml").read_text(encoding="utf-8")
        self.assertIn("seven-block-evidence", source)
        self.assertIn("faro-protocol-gate.py --mode ci", source)
        self.assertNotRegex(source, r"(?m)^  protocol-guard:\n    if:")

class RecordedResult(unittest.TextTestResult):
    def __init__(self, *args, **kwargs):
        super().__init__(*args, **kwargs)
        self.passed = []
    def addSuccess(self, test):
        super().addSuccess(test)
        self.passed.append(test)

def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--xml", default="h2-results/TEST-faro-legacy-dispatch-h2.xml")
    args = parser.parse_args()
    result = unittest.TextTestRunner(verbosity=2, resultclass=RecordedResult).run(
        unittest.defaultTestLoader.loadTestsFromTestCase(LegacyDispatchTests))
    xml = ET.Element("testsuite", name="FaroLegacyDispatchH2", tests=str(result.testsRun),
                     failures=str(len(result.failures)), errors=str(len(result.errors)),
                     skipped=str(len(result.skipped)))
    for case in result.passed:
        ET.SubElement(xml, "testcase", name=case._testMethodName, classname="LegacyDispatchTests")
    for type_name, collection in (("failure", result.failures), ("error", result.errors)):
        for case, detail in collection:
            element = ET.SubElement(xml, "testcase", name=case._testMethodName,
                                    classname="LegacyDispatchTests")
            ET.SubElement(element, type_name).text = detail
    for case, why in result.skipped:
        element = ET.SubElement(xml, "testcase", name=case._testMethodName,
                                classname="LegacyDispatchTests")
        ET.SubElement(element, "skipped").text = why
    target = Path(args.xml)
    target.parent.mkdir(parents=True, exist_ok=True)
    ET.ElementTree(xml).write(target, encoding="utf-8", xml_declaration=True)
    return 0 if result.wasSuccessful() else 1

if __name__ == "__main__":
    sys.exit(main())
