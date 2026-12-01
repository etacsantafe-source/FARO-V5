#!/usr/bin/env python3
"""FARO C1C1C1: ten independent SQLite/WAL subprocess writers, TEST ONLY.

A cooperative handshake is NOT evidence that unregistered external writers
are absent. All databases live under TemporaryDirectory, all SQLite reads of
captured data use OFFLINE copies, and no FARO production owner is imported.
"""
import argparse
import os
from pathlib import Path
import select
import secrets
import sqlite3
import subprocess
import sys
import unittest
from xml.etree import ElementTree as ET

import test_b3c3c1c0_wal_fixture_matrix as base
import test_b3c3c1c1b_identity_journal_guard as identity
import test_b3c3c1c1c0_cross_db_epoch_guard as epoch


def worker_main(db, nonce, slot):
    connection = sqlite3.connect(db, timeout=4)
    connection.execute("PRAGMA wal_autocheckpoint=0")
    print(f"REGISTER|{slot}|{nonce}|{os.getpid()}", flush=True)
    paused = False
    try:
        for raw in sys.stdin:
            command = raw.rstrip("\n")
            if command == f"PAUSE {nonce}":
                paused = True
                print(f"ACK|{slot}|{nonce}|{os.getpid()}", flush=True)
            elif command == f"RELEASE {nonce}":
                paused = False
                print(f"RELEASED|{slot}|{nonce}|{os.getpid()}", flush=True)
            elif command == "PAUSE_SILENT":
                # Simulates a registered process failing to acknowledge a barrier.
                continue
            elif command == "EXIT":
                break
            elif command == "WRITE":
                if paused:
                    print("DENIED_PAUSED", flush=True)
                else:
                    connection.execute("INSERT INTO wal_fixture(label) VALUES ('child-wrote')")
                    connection.commit()
                    print(f"WROTE|{slot}|{nonce}|{os.getpid()}", flush=True)
            else:
                print("REJECTED_COMMAND", flush=True)
    finally:
        connection.close()


def send(proc, command):
    if proc.poll() is not None:
        raise ValueError("registered writer is dead")
    proc.stdin.write(command + "\n")
    proc.stdin.flush()


def receive(proc, seconds=5.0):
    ready, _, _ = select.select([proc.stdout], [], [], seconds)
    if not ready:
        raise TimeoutError("writer ACK timed out")
    line = proc.stdout.readline()
    if not line:
        raise ValueError("writer closed acknowledgment channel")
    return line.strip()


class CooperativeBarrier:
    """Ephemeral test harness only; not a production grant or OS lock."""

    def __init__(self, registered):
        self.registered = tuple(registered)
        self.acks = {}
        self.revoked = False

    def collect(self, skip=frozenset()):
        for slot, nonce, pid, proc in self.registered:
            if slot in skip:
                continue
            send(proc, f"PAUSE {nonce}")
            packet = receive(proc).split("|")
            self.acks[slot] = tuple(packet)

    def require(self):
        if self.revoked:
            raise ValueError("cooperative lab witness revoked")
        if len(self.registered) != 10 or len(self.acks) != 10:
            raise ValueError("missing ACK from ten registered writers")
        for slot, nonce, pid, proc in self.registered:
            if proc.poll() is not None:
                raise ValueError("registered writer identity changed or exited")
            if self.acks.get(slot) != ("ACK", str(slot), nonce, str(pid)):
                raise ValueError("writer identity or nonce mismatch")

    def release_cooperators(self):
        # Only child processes of this lab that actually ACKed are released.
        for slot, nonce, pid, proc in self.registered:
            if slot not in self.acks or proc.poll() is not None:
                continue
            send(proc, f"RELEASE {nonce}")
            reply = receive(proc)
            if reply != f"RELEASED|{slot}|{nonce}|{pid}":
                raise ValueError("unexpected lab writer RELEASE")
        self.acks.clear()


class MultiwriterQuiescenceGuardTest(unittest.TestCase):
    close_writers = base.SqliteWalSandboxTest.close_writers

    def setUp(self):
        base.SqliteWalSandboxTest.setUp(self)
        for connection in self.writers:
            connection.execute("CREATE TABLE epoch_record (epoch INTEGER NOT NULL)")
            connection.execute("INSERT INTO epoch_record(epoch) VALUES (42)")
            connection.commit()
        self.processes = []
        self.addCleanup(self.stop_all)
        self.registered = [self.start_worker(slot, db) for slot, db in enumerate(self.paths)]

    def start_worker(self, slot, db):
        nonce = secrets.token_hex(14)
        proc = subprocess.Popen(
            [sys.executable, "-u", str(Path(__file__).resolve()),
             "--worker", str(db), nonce, str(slot)],
            stdin=subprocess.PIPE, stdout=subprocess.PIPE,
            stderr=subprocess.DEVNULL, text=True, bufsize=1,
        )
        self.processes.append(proc)
        registration = receive(proc).split("|")
        expected = ["REGISTER", str(slot), nonce, str(proc.pid)]
        self.assertEqual(registration, expected)
        return (slot, nonce, proc.pid, proc)

    def stop_all(self):
        for proc in self.processes:
            if proc.poll() is None:
                try:
                    send(proc, "EXIT")
                    proc.wait(timeout=2)
                except (ValueError, BrokenPipeError, subprocess.TimeoutExpired):
                    proc.kill()
                    proc.wait(timeout=2)
            for pipe in (proc.stdin, proc.stdout):
                if pipe is not None and not pipe.closed:
                    pipe.close()

    def barrier(self, skip=frozenset()):
        witness = CooperativeBarrier(self.registered)
        witness.collect(skip)
        return witness

    def capture(self, witness, after_manifest=None):
        return epoch.offline_cross_db_epoch(
            self.paths, self.source, self.snapshot, witness,
            after_manifest=after_manifest)

    def test_ten_registered_subprocesses_ack_and_unchanged_wal_copy_epoch(self):
        before = identity.manifest(self.paths)
        witness = self.barrier()
        original, observed, value = self.capture(witness)
        self.assertEqual(10, len(observed))
        self.assertEqual(42, value)
        self.assertEqual(before, original)
        self.assertEqual(before, identity.manifest(self.paths))

    def test_missing_one_writer_ack_blocks_before_copy(self):
        witness = self.barrier(skip={9})
        with self.assertRaisesRegex(ValueError, "missing ACK"):
            self.capture(witness)
        self.assertFalse(self.snapshot.exists())

    def test_foreign_process_forged_nonce_and_pid_is_rejected(self):
        witness = self.barrier()
        forged_pid = subprocess.run(
            [sys.executable, "-c", "import os; print(os.getpid())"],
            capture_output=True, text=True, check=True, timeout=4,
        ).stdout.strip()
        witness.acks[0] = ("ACK", "0", "forged-nonce", forged_pid)
        with self.assertRaisesRegex(ValueError, "identity or nonce"):
            self.capture(witness)
        self.assertFalse(self.snapshot.exists())

    def test_restart_same_database_path_changes_registered_identity(self):
        witness = self.barrier()
        first = self.registered[0]
        send(first[3], "EXIT")
        first[3].wait(timeout=3)
        replacement = self.start_worker(0, self.paths[0])
        self.assertNotEqual(first[2], replacement[2])
        with self.assertRaisesRegex(ValueError, "identity changed"):
            self.capture(witness)
        self.assertFalse(self.snapshot.exists())

    def test_nonregistered_external_writer_after_acks_fails_closed(self):
        witness = self.barrier()
        def rogue():
            subprocess.run(
                [sys.executable, "-c",
                 "import sqlite3,sys; c=sqlite3.connect(sys.argv[1],timeout=4); "
                 "c.execute(\"INSERT INTO wal_fixture(label) VALUES ('outsider')\"); "
                 "c.commit(); c.close()",
                 str(self.paths[6])],
                check=True, capture_output=True, text=True, timeout=6,
            )
        with self.assertRaises((ValueError, FileNotFoundError)):
            self.capture(witness, after_manifest=rogue)

    def test_revoked_handshake_during_copy_cannot_accept_snapshot(self):
        witness = self.barrier()
        def revoke():
            witness.revoked = True
        with self.assertRaisesRegex(ValueError, "witness revoked"):
            self.capture(witness, after_manifest=revoke)

    def test_timeout_releases_cooperators_and_terminates_owned_children(self):
        witness = self.barrier(skip={9})
        send(self.registered[9][3], "PAUSE_SILENT")
        with self.assertRaisesRegex(TimeoutError, "ACK timed out"):
            receive(self.registered[9][3], seconds=0.1)
        with self.assertRaisesRegex(ValueError, "missing ACK"):
            witness.require()
        witness.release_cooperators()
        self.assertFalse(self.snapshot.exists())
        self.stop_all()
        self.assertTrue(all(p.poll() is not None for p in self.processes))


def emit_xml(test_class, xml):
    suite = unittest.defaultTestLoader.loadTestsFromTestCase(test_class)
    tests = [item.id().split(".")[-1] for item in suite]
    result = unittest.TextTestRunner(verbosity=2, stream=sys.stdout).run(suite)
    failures = {item.id().split(".")[-1] for item, _ in result.failures}
    errors = {item.id().split(".")[-1] for item, _ in result.errors}
    root = ET.Element("testsuite", name=test_class.__name__, tests=str(result.testsRun),
                      failures=str(len(failures)), errors=str(len(errors)),
                      skipped=str(len(result.skipped)))
    for name in tests:
        case = ET.SubElement(root, "testcase", classname=test_class.__name__, name=name)
        if name in failures:
            ET.SubElement(case, "failure", message="see job stdout")
        if name in errors:
            ET.SubElement(case, "error", message="see job stdout")
    xml.parent.mkdir(parents=True, exist_ok=True)
    ET.ElementTree(root).write(xml, encoding="utf-8", xml_declaration=True)
    if result.wasSuccessful() and result.testsRun == 7 and len(set(tests)) == 7:
        print("B3C3C1C1C1_TEN_SUBPROCESS_QUIESCENCE_XML7_OF7_PASS_TEST_ONLY_OWNER_NO_GO")
    else:
        sys.exit(1)


if __name__ == "__main__":
    if len(sys.argv) == 5 and sys.argv[1] == "--worker":
        worker_main(sys.argv[2], sys.argv[3], sys.argv[4])
    else:
        parser = argparse.ArgumentParser()
        parser.add_argument("--xml", required=True, type=Path)
        args = parser.parse_args()
        emit_xml(MultiwriterQuiescenceGuardTest, args.xml)
