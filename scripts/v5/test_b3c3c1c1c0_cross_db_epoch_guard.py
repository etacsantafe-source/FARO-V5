#!/usr/bin/env python3
"""C1C1C0 TEST ONLY: synthetic cross-DB epoch integrity, never owner admission.

Every source SQLite belongs to TemporaryDirectory; source WAL stays open.
The observer opens SQLite solely on copied bytes outside the observed root.
Epoch markers in this lab are NOT a durable or authenticated quiescence grant.
"""
import argparse
import sqlite3
import subprocess
import sys
import unittest
from pathlib import Path
from xml.etree import ElementTree as ET

import test_b3c3c1c0_wal_fixture_matrix as base
import test_b3c3c1c1b_identity_journal_guard as identity


class ExperimentalWitness:
    """Explicit lab input, not an authority against uncooperative writers."""
    def __init__(self):
        self.live = True

    def require(self):
        if not self.live:
            raise ValueError("experimental quiescence witness revoked")


def offline_cross_db_epoch(paths, source, output, witness, after_manifest=None):
    witness.require()
    original = identity.guarded_copy(
        paths, source, output, after_manifest=after_manifest)
    witness.require()
    observed = base.read_copied_snapshot(
        paths, source, output, base.VERSIONS[0] + base.VERSIONS[1])
    if len(observed) != 10:
        raise ValueError("expected ten independently valid WAL databases")
    epochs = []
    for db in paths:
        copied = output / db.relative_to(source)
        with sqlite3.connect(copied.as_uri() + "?mode=ro", uri=True) as conn:
            conn.execute("PRAGMA query_only=ON")
            value = conn.execute("SELECT epoch FROM epoch_record").fetchall()
            if len(value) != 1 or type(value[0][0]) is not int:
                raise ValueError("missing sole synthetic cross-db epoch")
            epochs.append(value[0][0])
    if len(epochs) != 10 or len(set(epochs)) != 1:
        raise ValueError("cross-db epoch mismatch between individually healthy SQLite databases")
    if identity.manifest(paths) != original:
        raise ValueError("source changed after copied offline interpretation")
    witness.require()
    return original, observed, epochs[0]


class CrossDbEpochGuardTest(unittest.TestCase):
    close_writers = base.SqliteWalSandboxTest.close_writers

    def setUp(self):
        base.SqliteWalSandboxTest.setUp(self)
        for writer in self.writers:
            writer.execute("CREATE TABLE epoch_record (epoch INTEGER NOT NULL)")
            writer.execute("INSERT INTO epoch_record(epoch) VALUES (42)")
            writer.commit()
        self.witness = ExperimentalWitness()

    def capture(self, after_manifest=None):
        return offline_cross_db_epoch(
            self.paths, self.source, self.snapshot, self.witness,
            after_manifest=after_manifest)

    def test_epoch_consistent_ten_wal_database_offline_snapshot_accepts_in_lab(self):
        before, observed, epoch = self.capture()
        self.assertEqual(epoch, 42)
        self.assertEqual(10, len(observed))
        self.assertEqual(before, identity.manifest(self.paths))

    def test_target_epoch_mismatch_rejected_despite_individual_sqlite_integrity(self):
        self.writers[5].execute("UPDATE epoch_record SET epoch=99")
        self.writers[5].commit()
        with self.assertRaisesRegex(ValueError, "cross-db epoch mismatch"):
            self.capture()

    def test_source_epoch_mismatch_rejected_despite_individual_sqlite_integrity(self):
        self.writers[0].execute("UPDATE epoch_record SET epoch=91")
        self.writers[0].commit()
        with self.assertRaisesRegex(ValueError, "cross-db epoch mismatch"):
            self.capture()

    def test_noncooperating_external_writer_injects_cross_db_torn_epoch_rejected(self):
        database = self.paths[8]
        def external_writer():
            subprocess.run(
                [sys.executable, "-c",
                 "import sqlite3,sys; c=sqlite3.connect(sys.argv[1]); "
                 "c.execute('UPDATE epoch_record SET epoch=777'); "
                 "c.commit(); c.close()",
                 str(database)],
                check=True, timeout=8, capture_output=True)
        with self.assertRaisesRegex(ValueError, "identity drift|source changed"):
            self.capture(after_manifest=external_writer)

    def test_revoked_quiescence_witness_rejected_before_offline_read(self):
        self.witness.live = False
        with self.assertRaisesRegex(ValueError, "witness revoked"):
            self.capture()
        self.assertFalse(self.snapshot.exists())

    def test_source_tree_unchanged_and_no_direct_live_sqlite_open(self):
        source_before = identity.manifest(self.paths)
        _, observed, epoch = self.capture()
        self.assertEqual(epoch, 42)
        self.assertEqual(len(observed), 10)
        self.assertEqual(identity.manifest(self.paths), source_before)
        with self.assertRaisesRegex(ValueError, "never open SQLite directly"):
            base.read_copied_snapshot(
                self.paths, self.source, self.source,
                base.VERSIONS[0] + base.VERSIONS[1])


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--xml", required=True, type=Path)
    args = parser.parse_args()
    suite = unittest.defaultTestLoader.loadTestsFromTestCase(CrossDbEpochGuardTest)
    names = [case.id().split(".")[-1] for case in suite]
    outcome = unittest.TextTestRunner(verbosity=2, stream=sys.stdout).run(suite)
    failures = {case.id().split(".")[-1] for case, _ in outcome.failures}
    errors = {case.id().split(".")[-1] for case, _ in outcome.errors}
    root = ET.Element("testsuite", name="CrossDbEpochGuardTest",
                      tests=str(outcome.testsRun), failures=str(len(failures)),
                      errors=str(len(errors)), skipped=str(len(outcome.skipped)))
    for name in names:
        child = ET.SubElement(root, "testcase", name=name, classname="CrossDbEpochGuardTest")
        if name in failures:
            ET.SubElement(child, "failure", message="see runner stdout")
        if name in errors:
            ET.SubElement(child, "error", message="see runner stdout")
    args.xml.parent.mkdir(parents=True, exist_ok=True)
    ET.ElementTree(root).write(args.xml, encoding="utf-8", xml_declaration=True)
    if outcome.wasSuccessful() and outcome.testsRun == 6 and len(set(names)) == 6:
        print("B3C3C1C1C0_CROSS_DB_EPOCH_TEST_ONLY_XML6_OF6_PASS_OWNER_NO_GO")
    else:
        sys.exit(1)
