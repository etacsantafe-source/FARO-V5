#!/usr/bin/env python3
"""C1C1A TEST ONLY: non-cooperating WAL writer and identity ABA characterization.

Explicitly captures TWO blind spots of a byte-only snapshot (inode ABA and
unexpected rollback journal); B7 for this test NEVER authorizes owner/runtime.
"""
import argparse
import os
from pathlib import Path
import shutil
import subprocess
import sys
import unittest
from xml.etree import ElementTree as ET
import test_b3c3c1c0_wal_fixture_matrix as baseline

class InterprocessWalAdversarialTest(unittest.TestCase):
    close_writers = baseline.SqliteWalSandboxTest.close_writers
    copied = baseline.SqliteWalSandboxTest.copied
    observed = baseline.SqliteWalSandboxTest.observed

    def setUp(self):
        baseline.SqliteWalSandboxTest.setUp(self)

    def external(self, body, *arguments):
        cmd=[sys.executable, '-c', body, *map(str,arguments)]
        result=subprocess.run(cmd,check=True,timeout=8,capture_output=True,text=True)
        self.assertEqual(0,result.returncode)

    def test_external_writer_committed_wal_insert_fails_double_manifest(self):
        db=self.paths[0]
        def race():
            self.external('import sqlite3,sys; c=sqlite3.connect(sys.argv[1]); '
                          "c.execute(\"INSERT INTO wal_fixture(label) VALUES ('external-wal')\"); "
                          'c.commit(); c.close()',db)
        with self.assertRaises((ValueError, FileNotFoundError)):
            self.copied(after_first_manifest=race)

    def test_external_writer_changed_schema_version_fails_double_manifest(self):
        db=self.paths[5]
        def race():
            self.external('import sqlite3,sys; c=sqlite3.connect(sys.argv[1]); '
                          'c.execute("PRAGMA user_version=999"); c.commit(); c.close()',db)
        with self.assertRaises((ValueError, FileNotFoundError)):
            self.copied(after_first_manifest=race)

    def test_external_sidecar_symlink_swap_fails_closed(self):
        wal=self.paths[0].with_name(self.paths[0].name+'-wal')
        other=self.paths[1].with_name(self.paths[1].name+'-wal')
        def race():
            self.external('import os,sys; os.unlink(sys.argv[1]); os.symlink(sys.argv[2],sys.argv[1])',wal,other)
        with self.assertRaises((ValueError,OSError)):
            self.copied(after_first_manifest=race)

    def test_identical_bytes_inode_aba_exposes_missing_identity_assertion(self):
        db=self.paths[0]
        before_ino=db.stat().st_ino
        def race():
            replacement=db.with_name('same-bytes-replacement.tmp')
            shutil.copy2(db,replacement)
            os.replace(replacement,db)
        observed=self.copied(after_first_manifest=race)
        self.assertNotEqual(before_ino,db.stat().st_ino)
        self.assertEqual(observed,baseline.manifest(self.paths))
        # Warning: this PROVES that bytes+size alone cannot grant rooted owner capability.

    def test_unexpected_rollback_journal_exposes_missing_sidecar_assertion(self):
        journal=self.paths[0].with_name(self.paths[0].name+'-journal')
        def race():
            self.external('import sys; open(sys.argv[1],"wb").write(b"unexpected-journal")',journal)
        observed=self.copied(after_first_manifest=race)
        self.assertTrue(journal.exists())
        self.assertEqual(observed,baseline.manifest(self.paths))
        # Demonstrates another gap; this sandbox NEVER authorizes source admission.

if __name__=='__main__':
    ap=argparse.ArgumentParser(); ap.add_argument('--xml',required=True,type=Path)
    a=ap.parse_args()
    suite=unittest.defaultTestLoader.loadTestsFromTestCase(InterprocessWalAdversarialTest)
    names=[x.id().split('.')[-1] for x in suite]
    result=unittest.TextTestRunner(verbosity=2,stream=sys.stdout).run(suite)
    fail={x.id().split('.')[-1] for x,_ in result.failures}
    errs={x.id().split('.')[-1] for x,_ in result.errors}
    root=ET.Element('testsuite',name='InterprocessWalAdversarialTest',
                    tests=str(result.testsRun),failures=str(len(fail)),
                    errors=str(len(errs)),skipped=str(len(result.skipped)))
    for name in names:
        case=ET.SubElement(root,'testcase',name=name,classname='InterprocessWalAdversarialTest')
        if name in fail: ET.SubElement(case,'failure',message='see runner stdout')
        if name in errs: ET.SubElement(case,'error',message='see runner stdout')
    a.xml.parent.mkdir(parents=True,exist_ok=True)
    ET.ElementTree(root).write(a.xml,encoding='utf-8',xml_declaration=True)
    if result.wasSuccessful() and result.testsRun==5:
        print('B3C3C1C1A_INTERPROCESS_WAL_NEGATIVE_XML5_OF5_PASS_OWNER_NO_GO')
    else: sys.exit(1)
