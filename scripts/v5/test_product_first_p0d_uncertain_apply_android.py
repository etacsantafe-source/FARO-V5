"""Observe genuine interrupted Apply on the exact synthetic ProductFirst DEV APK."""
from hashlib import sha256
import json
import os
from pathlib import Path
import re
import sqlite3
import tempfile
import time

import pexpect
import pytest

from scripts.v5.test_product_first_g5b_real_split_focus import APP, BOUNDS, Device as Emulator, visible

COORDINATOR = "ar.com.faro.v5.kernel.apply.ReviewedConversationApplyCoordinator"
GEN = sha256(b"p004d2-product-expense-sql16").hexdigest()
ROOT = "no_backup/faro-p2-sql16-productfirst-expense-write-v1/generations/generation-" + GEN
WORK = "no_backup/faro-product-first-dev-root"
WITNESS = "no_backup/faro-p004d2-exact-expense-intent-v1.witness"
COMPANIONS = ("workspace.db", "auxiliary.db", "commercial-evidence.db", "web-evidence.db")
OPEN = "Revisar gasto ficticio DEV · ARS 12,34"
RECOVER = "Verificar recibo sin reaplicar"
APPLY = "Registrar gasto ficticio"


class Device(Emulator):
    def click(self, label, wanted, *, scroll=None):
        nodes = self.find(label, wanted, scroll=scroll)
        matches = self.matching(nodes, wanted)
        clickable = [n for n in matches if n.get("clickable") == "true" and n.get("enabled") == "true"]
        bounds = {n.get("bounds", "") for n in (clickable or matches)}
        boxes = []
        for box in bounds:
            m = BOUNDS.fullmatch(box)
            assert m, (label, wanted, box)
            l, t, r, bottom = map(int, m.groups())
            if r > l and bottom > t:
                boxes.append((l, t, r, bottom))
        centers = {((l + r) // 2, (t + b) // 2) for l,t,r,b in boxes}
        assert len(centers) == 1, (label, wanted, bounds)
        outer = max(boxes, key=lambda b: (b[2] - b[0]) * (b[3] - b[1]))
        assert all(outer[0] <= l < r <= outer[2] and outer[1] <= t < b <= outer[3]
                   for l,t,r,b in boxes), (label, wanted, bounds)
        self.tap(*next(iter(centers)))

def file_exists(d, path):
    return d.shell("run-as", APP, "sh", "-c", "'test -f " + path + " && echo yes || echo no'") == "yes"


def read(d, path):
    return d.adb("exec-out", "run-as", APP, "cat", path)


def sql(d, path, queries):
    with tempfile.TemporaryDirectory() as folder:
        local = Path(folder) / "snapshot.db"
        for suffix in ("", "-wal", "-shm", "-journal"):
            source = path + suffix
            if not suffix or file_exists(d, source):
                Path(str(local) + suffix).write_bytes(read(d, source))
        with sqlite3.connect(local.as_uri() + "?mode=ro", uri=True) as cn:
            assert cn.execute("PRAGMA quick_check").fetchall() == [("ok",)]
            return {name: cn.execute(query).fetchall() for name, query in queries.items()}


def snapshot(d, label, expecting_review=True):
    root = d.shell("run-as", APP, "ls", "-1", "no_backup")
    assert not any(re.search(r"-(budget|finance|account|transfer)-write-v1$", line)
                   for line in root.splitlines())
    rv = sql(d, ROOT + "/reality.db", {
        "attempts": "SELECT transaction_id,plan_fingerprint,state FROM apply_attempt ORDER BY 1",
        "receipts": "SELECT receipt_id,transaction_id,plan_fingerprint FROM execution_receipt ORDER BY 1",
        "revision": "SELECT revision FROM finance_state",
        "entries": "SELECT entry_id,account_id,kind,currency_code,amount_minor FROM finance_entry ORDER BY 1",
        "untouched": "SELECT (SELECT count(*) FROM finance_transfer), (SELECT count(*) FROM finance_budget_limit), (SELECT count(*) FROM reality_outbox)",
    })
    work_paths = d.shell("run-as", APP, "find", WORK, "-type", "f", "-name", "workspace.db").splitlines()
    assert work_paths and all(path.startswith(WORK + "/") and re.fullmatch(r"[\w./-]+", path) for path in work_paths)
    reviews = []
    for p in work_paths:
        reviews.extend(sql(d, p, {"review": "SELECT conversation_id,review_id,fingerprint,state,transaction_id,receipt_id FROM workspace_plan_review"})["review"])
    assert len(reviews) == int(expecting_review), reviews
    rv["review"] = reviews
    rv["witness_digest"] = sha256(read(d, WITNESS)).hexdigest() if file_exists(d, WITNESS) else None
    rv["companions"] = {f: sha256(read(d, ROOT + "/" + f)).hexdigest() for f in COMPANIONS}
    d.save(label + "-sqlite.json", json.dumps(rv, indent=2))
    return rv


def nodes_text(d, label):
    return d.strings(d.ui(label))


def wait_text(d, label, value):
    deadline = time.monotonic() + 36
    while time.monotonic() < deadline:
        t = nodes_text(d, label)
        if any(value in s for s in t):
            return t
        d.shell("input", "swipe", "600", str(d.height * 80 // 100), "600",
                str(d.height * 43 // 100), "400")
    raise AssertionError(f"{label}: missing real UI state {value!r}")


def start_chat(d, marker):
    d.click("first-use", "Empezar una conversación")
    deadline = time.monotonic() + 30
    while time.monotonic() < deadline:
        nodes = d.ui("editor")
        boxes = [n.get("bounds", "") for n in nodes if n.get("class") == "android.widget.EditText"]
        if boxes:
            box = BOUNDS.fullmatch(boxes[-1])
            assert box
            l, t, r, b = map(int, box.groups())
            d.tap((l + r) // 2, (t + b) // 2)
            d.shell("input", "text", marker)
            d.click("send", "Enviar")
            # Hide IME by the actual system back key only if currently shown.
            if "mInputShown=true" in d.shell("dumpsys", "input_method"):
                d.shell("input", "keyevent", "KEYCODE_BACK")
            d.find("sent", marker)
            return
    raise AssertionError("Chat editor never mounted")


def install(d):
    apk = Path(os.environ["P0D_APK"])
    assert apk.is_file()
    existing = d.shell("pm", "list", "packages", APP)
    if f"package:{APP}" in existing.splitlines():
        d.adb("uninstall", APP)
    d.adb("install", str(apk))
    installed = d.shell("pm", "path", APP)
    assert re.fullmatch(r"package:/[\w./~=-]+/base\.apk", installed), installed
    actual = d.shell("sha256sum", installed.removeprefix("package:")).split()[0]
    assert actual == sha256(apk.read_bytes()).hexdigest()
    d.save("installed-sha256.txt", actual)


def cut(d, pid, line, method):
    serial = d.prefix[-1]
    # adb jdwp is streaming; sample only the admitted emulator/PID and bound the probe.
    listing = pexpect.spawn("adb", ["-s", serial, "jdwp"], encoding="utf-8", timeout=12)
    try:
        listing.expect(r"(?m)^" + pid + r"\r?$")
    finally:
        listing.close(force=True)
    port = d.adb("forward", "tcp:0", "jdwp:" + pid).decode().strip()
    assert port.isdigit() and 1024 <= int(port) <= 65535
    try:
        with (d.out / "debugger.txt").open("w", encoding="utf-8") as log:
            jdb = pexpect.spawn("jdb", ["-attach", "127.0.0.1:" + port], encoding="utf-8", timeout=35)
            try:
                jdb.logfile_read = log
                jdb.expect(r">\s*")
                jdb.sendline(f"stop at {COORDINATOR}:{line}")
                jdb.expect(r"(?:Set breakpoint|Deferring breakpoint)")
                d.click("apply-gesture", APPLY, scroll=False)
                hit = jdb.expect(r'Breakpoint hit:.*' + re.escape(COORDINATOR + "." + method)
                                 + r"\(\), line=" + str(line) + r"\b")
                assert hit == 0 and d.pid() == pid
                jdb.sendline("where")
                jdb.expect(re.escape(COORDINATOR + "." + method))
                jdb.expect(r"ReviewedConversationApplyCoordinator\.kt:" + str(line))
                d.save("cut-proof.txt", f"pid={pid} source={COORDINATOR}.{method}:{line}")
                d.shell("am", "force-stop", "--user", "0", APP)
            finally:
                # Never resume suspended Apply, even if the observation failed.
                d.shell("am", "force-stop", "--user", "0", APP)
                jdb.close(force=True)
    finally:
        d.adb("forward", "--remove", "tcp:" + port)


def run_case(key, line, method, committed):
    d = Device(Path(os.environ["P0D_EVIDENCE"]) / key)
    install(d)
    d.start()
    d.focus(APP, "first-focus", lambda dump, task: visible(dump, task, "fullscreen"))
    marker = "P0DExpense" + key
    start_chat(d, marker)
    d.open_section("Finanzas")
    d.click("open-review", OPEN, scroll=False)
    d.click("approve-review", "Confirmar gasto ficticio", scroll=False)
    d.find("approved", APPLY, scroll=False)
    initial = snapshot(d, "before-cut")
    chat, review, fingerprint, state, transaction, receipt = initial["review"][0]
    assert state == "APPROVED" and transaction is None and receipt is None
    assert initial["attempts"] == initial["entries"] == initial["receipts"] == []
    assert initial["revision"] == [(1,)] and initial["witness_digest"] is None
    old_pid = d.pid()
    cut(d, old_pid, line, method)
    assert not d.shell("sh", "-c", "'pidof " + APP + " || true'")
    cold = snapshot(d, "after-process-death")
    row = cold["review"][0]
    assert row[:3] == (chat, review, fingerprint)
    assert row[3] in ("APPLYING", "RECOVERING_UNKNOWN") and row[4] and row[5] is None
    tx = row[4]
    state = "COMMITTED" if committed else "PREPARED"
    assert cold["attempts"] == [(tx, fingerprint, state)], cold["attempts"]
    assert cold["untouched"] == initial["untouched"] == [(0, 0, 0)]
    assert cold["companions"] == initial["companions"]
    if committed:
        [(receipt, rt, rf)] = cold["receipts"]
        assert (rt, rf) == (tx, fingerprint)
        assert cold["witness_digest"] and cold["revision"] == [(2,)]
        assert cold["entries"] == [("p004d2-single-expense", "p004d2-fixture-ars", "EXPENSE", "ARS", 1234)]
    else:
        assert not cold["receipts"] and not cold["entries"] and not cold["witness_digest"]
        assert cold["revision"] == [(1,)]

    d.start()
    d.focus(APP, "restarted-focus", lambda dump, task: visible(dump, task, "fullscreen"))
    new_pid = d.pid()
    assert new_pid != old_pid
    # The pending drawer row is unique; verify the original timeline message.
    d.click("open-chat-drawer", "Abrir menú")
    deadline = time.monotonic() + 35
    while time.monotonic() < deadline:
        rows = [s for s in nodes_text(d, "pending-chat") if s.endswith(" · Cambios pendientes")]
        if rows:
            assert len(rows) == 1, rows
            d.click("select-pending-chat", rows[0])
            break
    else:
        raise AssertionError("No unique pending Chat was exposed after restart")
    d.find("original-chat-marker", marker)
    d.open_section("Finanzas")
    d.click("reopen-review", OPEN, scroll=False)
    if committed:
        t = wait_text(d, "ui-uncertain", "Resultado pendiente de verificar.")
        assert not any("Recibo confirmado:" in s for s in t)
        assert APPLY not in t
        d.click("explicit-recovery", RECOVER, scroll=False)
        t = wait_text(d, "ui-original-receipt", "Recibo confirmado: " + receipt)
        assert APPLY not in t and RECOVER not in t
    else:
        t = wait_text(d, "ui-no-proof", "No se confirmó ningún resultado.")
        assert APPLY not in t and RECOVER not in t
        assert not any("Recibo confirmado:" in s for s in t)
    end = snapshot(d, "after-ui")
    assert all(end[k] == cold[k] for k in cold if k != "review")
    if committed:
        assert end["review"] == [(chat, review, fingerprint, "COMMITTED", tx, receipt)]
    else:
        assert end["review"] == cold["review"]
    d.save("result.txt", f"PASS checkpoint={state} old_pid={old_pid} new_pid={new_pid}")


def test_prepared_does_not_reapply():
    run_case("PREPARED", 134, "apply", False)


def test_committed_recovers_original_receipt_without_reapply():
    run_case("COMMITTED", 173, "reconcileCommitted", True)
