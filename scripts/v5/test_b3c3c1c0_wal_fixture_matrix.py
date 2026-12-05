#!/usr/bin/env python3
"""FARO V5 B3C3C1C0: isolated SQLite WAL copy/read characterization, TEST ONLY.

The source of the test is a disposable directory. This is NOT an atomic
snapshot across non-cooperating writers and creates NO production authority.
"""
import argparse
import hashlib
import os
from pathlib import Path
import shutil
import sqlite3
import stat
import sys
import tempfile
import unittest
from xml.etree import ElementTree as ET

DBS = ('reality.db', 'commercial-evidence.db', 'web-evidence.db', 'auxiliary.db', 'workspace.db')
# Names are explicit TEST fixtures. They are deliberately not production locators.
VERSIONS = ((15, 2, 2, 4, 4), (16, 2, 2, 4, 4))


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def safe_file(path):
    st = path.lstat()
    if not stat.S_ISREG(st.st_mode) or st.st_nlink != 1:
        raise ValueError(f'unsafe symlink/alias or non-regular file: {path.name}')
    return st.st_size, sha(path)


def names_for(db):
    return (db, db.with_name(db.name + '-wal'), db.with_name(db.name + '-shm'))


def manifest(db_paths):
    return {str(f): safe_file(f) for db in db_paths for f in names_for(db)}


def copy_stable_sandbox(db_paths, source_root, output, after_first_manifest=None):
    """Only copies for TEST after a quiescent fixture capture; no atomicity claim."""
    if output.is_relative_to(source_root):
        raise ValueError('snapshot output must be outside observed source tree')
    before = manifest(db_paths)
    if after_first_manifest:
        after_first_manifest()
    for db in db_paths:
        relative = db.relative_to(source_root)
        new_db = output / relative
        new_db.parent.mkdir(parents=True, exist_ok=True)
        for f in names_for(db):
            shutil.copy2(f, new_db.with_name(f.name), follow_symlinks=False)
    after = manifest(db_paths)
    if before != after:
        raise ValueError('source changed during copied test snapshot')
    for db in db_paths:
        new_db = output / db.relative_to(source_root)
        for f in names_for(db):
            target = new_db.with_name(f.name)
            if safe_file(target) != before[str(f)]:
                raise ValueError('copied test snapshot mismatches source digest')
    return before


def read_copied_snapshot(db_paths, source_root, output, versions):
    """mode=ro on OFFLINE copied bytes; never open real source SQLite."""
    if output.is_relative_to(source_root):
        raise ValueError('never open SQLite directly on live source in this test policy')
    observed = {}
    for db, version in zip(db_paths, versions):
        copied = output / db.relative_to(source_root)
        for f in names_for(copied):
            safe_file(f)
        # mode=ro, NOT immutable=1: WAL-only committed rows remain visible.
        with sqlite3.connect(copied.as_uri() + '?mode=ro', uri=True) as conn:
            conn.execute('PRAGMA query_only=ON')
            got_version = conn.execute('PRAGMA user_version').fetchone()[0]
            if got_version != version:
                raise ValueError(f'wrong schema user_version {got_version} expected {version}')
            if conn.execute('PRAGMA quick_check').fetchone()[0] != 'ok':
                raise ValueError('quick_check failed')
            if conn.execute('PRAGMA foreign_key_check').fetchone() is not None:
                raise ValueError('foreign_key_check failed')
            actual = conn.execute('SELECT label FROM wal_fixture').fetchall()
            expected = [(f'WAL-{db.parent.name}-{db.name}',)]
            if actual != expected:
                raise ValueError(f'missing WAL-only committed row {actual}')
            observed[str(db.relative_to(source_root))] = (version, actual)
    return observed


class SqliteWalSandboxTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory(prefix='faro-b3c3c1c0-')
        self.addCleanup(self.tmp.cleanup)
        self.sandbox = Path(self.tmp.name)
        self.source = self.sandbox / 'observed'
        self.source.mkdir()
        self.snapshot = self.sandbox / 'offline-snapshot'
        self.writers = []
        self.paths = []
        for gen, versions in zip(('source15', 'target16'), VERSIONS):
            folder = self.source / gen
            folder.mkdir()
            for db_name, version in zip(DBS, versions):
                path = folder / db_name
                writer = sqlite3.connect(path)
                self.writers.append(writer)
                self.assertEqual(writer.execute('PRAGMA journal_mode=WAL').fetchone()[0], 'wal')
                writer.execute('PRAGMA wal_autocheckpoint=0')
                writer.execute(f'PRAGMA user_version={version}')
                writer.execute('CREATE TABLE wal_fixture (id INTEGER PRIMARY KEY, label TEXT NOT NULL)')
                writer.execute('INSERT INTO wal_fixture(label) VALUES (?)',
                               (f'WAL-{gen}-{db_name}',))
                writer.commit()
                self.paths.append(path)
                for f in names_for(path):
                    self.assertTrue(f.exists(), f'{f} missing; material WAL fixture required')
                    self.assertGreater(f.stat().st_size, 0)
        self.addCleanup(self.close_writers)

    def close_writers(self):
        for conn in self.writers:
            conn.close()

    def copied(self, after_first_manifest=None):
        return copy_stable_sandbox(self.paths, self.source, self.snapshot,
                                   after_first_manifest=after_first_manifest)

    def observed(self):
        return read_copied_snapshot(self.paths, self.source, self.snapshot,
                                    VERSIONS[0] + VERSIONS[1])

    def test_real_ten_db_uncheckpointed_wal_survives_offline_mode_ro_and_preserves_source(self):
        before = self.copied()
        result = self.observed()
        self.assertEqual(10, len(result))
        self.assertEqual(before, manifest(self.paths))

    def test_source_direct_open_refused_even_if_uri_is_readonly(self):
        self.copied()
        with self.assertRaisesRegex(ValueError, 'never open SQLite directly'):
            read_copied_snapshot(self.paths, self.source, self.source, VERSIONS[0] + VERSIONS[1])

    def test_missing_wal_file_is_rejected_before_any_sql_query(self):
        self.copied()
        target = self.snapshot / 'target16' / (DBS[0] + '-wal')
        target.unlink()
        with self.assertRaises(FileNotFoundError):
            self.observed()

    def test_symlinked_wal_snapshot_is_rejected(self):
        self.copied()
        target = self.snapshot / 'source15' / (DBS[0] + '-wal')
        trusted = self.snapshot / 'source15' / (DBS[1] + '-wal')
        target.unlink()
        target.symlink_to(trusted)
        with self.assertRaisesRegex(ValueError, 'symlink/alias'):
            self.observed()

    def test_hardlinked_main_snapshot_is_rejected(self):
        self.copied()
        source = self.snapshot / 'source15' / DBS[0]
        os.link(source, self.snapshot / 'source15' / 'linked.db')
        with self.assertRaisesRegex(ValueError, 'symlink/alias'):
            self.observed()

    def test_wrong_target_schema_version_is_rejected(self):
        self.writers[5].execute('PRAGMA user_version=15')
        self.writers[5].commit()
        self.copied()
        with self.assertRaisesRegex(ValueError, 'wrong schema user_version'):
            self.observed()

    def test_source_wal_commit_during_copy_detected_before_acceptance(self):
        def mutate():
            self.writers[0].execute('INSERT INTO wal_fixture(label) VALUES (?)', ('raced',))
            self.writers[0].commit()
        with self.assertRaisesRegex(ValueError, 'source changed during copied'):
            self.copied(after_first_manifest=mutate)

    def test_changed_copied_wal_digest_never_counts_as_original_bytes(self):
        before = self.copied()
        target = self.snapshot / 'target16' / (DBS[0] + '-wal')
        with target.open('ab') as f:
            f.write(b'forged-wal-tail')
        self.assertNotEqual(safe_file(target),
                            before[str(self.source / 'target16' / (DBS[0] + '-wal'))])
        self.assertEqual(before, manifest(self.paths))


if __name__ == '__main__':
    argp = argparse.ArgumentParser()
    argp.add_argument('--xml', type=Path, required=True)
    args = argp.parse_args()
    suite = unittest.defaultTestLoader.loadTestsFromTestCase(SqliteWalSandboxTest)
    names = [item.id().split('.')[-1] for item in suite]
    outcome = unittest.TextTestRunner(verbosity=2, stream=sys.stdout).run(suite)
    failures = {test.id().split('.')[-1] for test, _ in outcome.failures}
    errors = {test.id().split('.')[-1] for test, _ in outcome.errors}
    root = ET.Element('testsuite', tests=str(outcome.testsRun), failures=str(len(failures)),
                      errors=str(len(errors)), skipped=str(len(outcome.skipped)),
                      name='SqliteWalSandboxTest')
    for name in names:
        tc = ET.SubElement(root, 'testcase', name=name, classname='SqliteWalSandboxTest')
        if name in failures:
            ET.SubElement(tc, 'failure', message='see test runner stdout')
        if name in errors:
            ET.SubElement(tc, 'error', message='see test runner stdout')
    args.xml.parent.mkdir(parents=True, exist_ok=True)
    ET.ElementTree(root).write(args.xml, encoding='utf-8', xml_declaration=True)
    if outcome.wasSuccessful() and outcome.testsRun == 8:
        print('B3C3C1C0_WAL_SANDBOX_XML8_OF8_PASS')
    else:
        sys.exit(1)
