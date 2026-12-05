#!/usr/bin/env python3
"""B3C3C1C1B TEST ONLY: identity-pinned offline copy and rollback-journal guards.

Not an atomic snapshot of uncooperative writers. Does not open source SQLite,
create a source sidecar, hold a FARO lease, or grant any Maintenance authority.
"""
import argparse
import hashlib
import os
from pathlib import Path
import shutil
import stat
import subprocess
import sys
import unittest
from xml.etree import ElementTree as ET
import test_b3c3c1c0_wal_fixture_matrix as base


def observed_files(paths):
    return tuple(file for db in paths for file in base.names_for(db))


def deny_journals(paths):
    for db in paths:
        journal = db.with_name(db.name + '-journal')
        try:
            journal.lstat()
        except FileNotFoundError:
            continue
        raise ValueError('unexpected rollback journal: ' + str(journal))


def stat_identity(st):
    if not stat.S_ISREG(st.st_mode) or st.st_nlink != 1:
        raise ValueError('not a single-link regular file')
    return (st.st_dev, st.st_ino, st.st_mode, st.st_nlink,
            st.st_size, st.st_mtime_ns, st.st_ctime_ns)


def opened_fd(path):
    flags = os.O_RDONLY | os.O_NOFOLLOW | getattr(os, 'O_CLOEXEC', 0)
    fd = os.open(path, flags)
    try:
        identity = stat_identity(os.fstat(fd))
        if stat_identity(path.lstat()) != identity:
            raise ValueError('path is not descriptor-pinned')
        return fd, identity
    except Exception:
        os.close(fd)
        raise


def identity_fingerprint(path):
    fd, identity = opened_fd(path)
    try:
        with os.fdopen(os.dup(fd), 'rb') as stream:
            digest = hashlib.file_digest(stream, 'sha256').hexdigest()
        if stat_identity(os.fstat(fd)) != identity or stat_identity(path.lstat()) != identity:
            raise ValueError('source changed during descriptor read')
        return identity, digest
    finally:
        os.close(fd)


def manifest(paths):
    deny_journals(paths)
    result = {}
    for file in observed_files(paths):
        deny_journals(paths)
        result[str(file)] = identity_fingerprint(file)
    deny_journals(paths)
    return result


def guarded_copy(paths, source_root, output, after_manifest=None,
                 after_first_file=None, after_first_open=None):
    """Fail-closed experimental copy, not a cross-file atomic read capability."""
    if output.resolve().is_relative_to(source_root.resolve()):
        raise ValueError('offline snapshot must be outside observed source root')
    before = manifest(paths)
    if after_manifest is not None:
        after_manifest()
    deny_journals(paths)
    for file_index, src in enumerate(observed_files(paths)):
        deny_journals(paths)
        fd, identity = opened_fd(src)
        try:
            if (identity, before[str(src)][1]) != before[str(src)]:
                raise ValueError('identity drift since first manifest')
            if file_index == 0 and after_first_open is not None:
                after_first_open()
            dest = output / src.relative_to(source_root)
            dest.parent.mkdir(parents=True, exist_ok=True)
            with os.fdopen(os.dup(fd), 'rb') as reader, dest.open('xb') as writer:
                shutil.copyfileobj(reader, writer)
            try:
                still_open = stat_identity(os.fstat(fd))
                still_named = stat_identity(src.lstat())
            except (ValueError, FileNotFoundError) as exc:
                raise ValueError('source descriptor/path identity diverged') from exc
            if still_open != identity or still_named != identity:
                raise ValueError('source descriptor/path identity diverged')
            dest_digest = hashlib.sha256(dest.read_bytes()).hexdigest()
            if dest_digest != before[str(src)][1] or dest.stat().st_size != identity[4]:
                raise ValueError('copy does not match source manifest bytes')
        finally:
            os.close(fd)
        if file_index == 0 and after_first_file is not None:
            after_first_file()
        deny_journals(paths)
    if manifest(paths) != before:
        raise ValueError('source identity/bytes drifted during copy')
    return before


class IdentityJournalGuardTest(unittest.TestCase):
    setUp = base.SqliteWalSandboxTest.setUp
    close_writers = base.SqliteWalSandboxTest.close_writers

    def snapshot_copy(self, **kwargs):
        return guarded_copy(self.paths, self.source, self.snapshot, **kwargs)

    @staticmethod
    def replace_identical(path):
        replacement = path.with_name(path.name + '.temporary-identical')
        shutil.copy2(path, replacement)
        os.replace(replacement, path)

    def test_ten_real_wal_databases_offline_visible_source_identity_stable(self):
        before = self.snapshot_copy()
        observed = base.read_copied_snapshot(self.paths, self.source, self.snapshot,
                                             base.VERSIONS[0] + base.VERSIONS[1])
        self.assertEqual(10, len(observed))
        self.assertEqual(before, manifest(self.paths))

    def test_identical_main_inode_aba_fails_closed(self):
        with self.assertRaisesRegex(ValueError, 'identity drift'):
            self.snapshot_copy(after_manifest=lambda: self.replace_identical(self.paths[0]))

    def test_identical_wal_inode_aba_fails_closed(self):
        wal = self.paths[0].with_name(self.paths[0].name + '-wal')
        with self.assertRaisesRegex(ValueError, 'identity drift'):
            self.snapshot_copy(after_manifest=lambda: self.replace_identical(wal))

    def test_identical_shm_inode_aba_fails_closed(self):
        shm = self.paths[0].with_name(self.paths[0].name + '-shm')
        with self.assertRaisesRegex(ValueError, 'identity drift'):
            self.snapshot_copy(after_manifest=lambda: self.replace_identical(shm))

    def test_preexisting_unexpected_journal_fails_before_copy(self):
        journal = self.paths[0].with_name(self.paths[0].name + '-journal')
        journal.write_bytes(b'unexpected')
        with self.assertRaisesRegex(ValueError, 'unexpected rollback journal'):
            self.snapshot_copy()

    def test_external_process_journal_between_manifests_fails_closed(self):
        journal = self.paths[1].with_name(self.paths[1].name + '-journal')
        def adversary():
            subprocess.run([sys.executable, '-c',
                'from pathlib import Path; import sys; Path(sys.argv[1]).write_bytes(b"surprise")',
                str(journal)], check=True, timeout=8)
        with self.assertRaisesRegex(ValueError, 'unexpected rollback journal'):
            self.snapshot_copy(after_manifest=adversary)

    def test_unexpected_journal_during_copy_fails_closed(self):
        journal = self.paths[2].with_name(self.paths[2].name + '-journal')
        with self.assertRaisesRegex(ValueError, 'unexpected rollback journal'):
            self.snapshot_copy(after_first_file=lambda: journal.write_bytes(b'raced'))

    def test_main_path_renamed_after_descriptor_open_fails_closed(self):
        with self.assertRaisesRegex(ValueError, 'identity diverged'):
            self.snapshot_copy(after_first_open=lambda: self.replace_identical(self.paths[0]))


if __name__ == '__main__':
    ap = argparse.ArgumentParser()
    ap.add_argument('--xml', required=True, type=Path)
    args = ap.parse_args()
    suite = unittest.defaultTestLoader.loadTestsFromTestCase(IdentityJournalGuardTest)
    names = [t.id().split('.')[-1] for t in suite]
    result = unittest.TextTestRunner(verbosity=2, stream=sys.stdout).run(suite)
    fail = {t.id().split('.')[-1] for t, _ in result.failures}
    errors = {t.id().split('.')[-1] for t, _ in result.errors}
    root = ET.Element('testsuite', name='IdentityJournalGuardTest', tests=str(result.testsRun),
                      failures=str(len(fail)), errors=str(len(errors)),
                      skipped=str(len(result.skipped)))
    for name in names:
        case = ET.SubElement(root, 'testcase', name=name, classname='IdentityJournalGuardTest')
        if name in fail:
            ET.SubElement(case, 'failure', message='runner stdout')
        if name in errors:
            ET.SubElement(case, 'error', message='runner stdout')
    args.xml.parent.mkdir(parents=True, exist_ok=True)
    ET.ElementTree(root).write(args.xml, encoding='utf-8', xml_declaration=True)
    if result.wasSuccessful() and result.testsRun == 8 and len(set(names)) == 8:
        print('B3C3C1C1B_IDENTITY_JOURNAL_ORIGINAL_XML8_OF8_PASS_TEST_ONLY_OWNER_NO_GO')
    else:
        sys.exit(1)
