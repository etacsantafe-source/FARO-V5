"""D09 differential: native Chat warning + explicit reconciliation after real process death.
Reuse the certified P0-D cut and read-only SQLite observation; no synthetic success port.
"""
from hashlib import sha256
import os
from pathlib import Path
import re
import subprocess
import tempfile
import time

from scripts.v5 import test_product_first_p0d_uncertain_apply_android as p0d

APP = p0d.APP
NOTICE = "Hay cambios pendientes en este Chat. Consultá su estado antes de iniciar otro gasto."
QUERY = "Consultar estado del gasto"
START = "Iniciar gasto ficticio · ARS 12,34"
UNKNOWN = "Resultado pendiente de verificar. No vuelvas a aplicar. Consultá Finanzas."


def verify_apk(d, label):
    apk = Path(os.environ["P0D_APK"])
    expected = sha256(apk.read_bytes()).hexdigest()
    pm = d.shell("pm", "path", APP)
    assert re.fullmatch(r"package:/[\w./~=-]+/base\.apk", pm), pm
    path = pm.removeprefix("package:")
    assert d.shell("sha256sum", path).split()[0] == expected
    assert int(d.shell("stat", "-c", "%s", path)) == apk.stat().st_size
    # Read-only provenance transfer. A single bounded retry may recover ADB transport;
    # never skip a mismatch, reinstall the app, or replace the binary.
    with tempfile.TemporaryDirectory() as tmp:
        pull = Path(tmp) / "base.apk"
        for attempt in (1, 2):
            try:
                d.adb("pull", path, str(pull))
                break
            except (AssertionError, subprocess.TimeoutExpired):
                if attempt == 2:
                    raise
                time.sleep(1)
                assert d.shell("pm", "path", APP) == pm
                assert d.shell("sha256sum", path).split()[0] == expected
        assert sha256(pull.read_bytes()).hexdigest() == expected
        assert pull.stat().st_size == apk.stat().st_size
    d.save(label + "-apk-sha256.txt", expected)
    d.save(label + "-apk-size.txt", str(apk.stat().st_size))
    d.save(label + "-apk-path.txt", pm)


def capture(d, label):
    png = d.adb("exec-out", "screencap", "-p")
    assert png.startswith(b"\x89PNG\r\n\x1a\n")
    (d.out / (label + ".png")).write_bytes(png)


def finance(d):
    d.open_section("Finanzas")
    # D25 moved the existing native Review controls out of Finance's home.
    d.click("visible-load", "Cargar movimiento", scroll=False)
    d.find("visible-review-entry", p0d.OPEN, scroll=False)
    d.click("open-review", p0d.OPEN, scroll=False)


def pending_chat(d):
    d.click("pending-drawer", "Abrir menú")
    deadline = time.monotonic() + 35
    while time.monotonic() < deadline:
        rows = [s for s in p0d.nodes_text(d, "pending-chat") if s.endswith(" · Cambios pendientes")]
        if rows:
            assert len(rows) == 1, rows
            d.click("select-pending-chat", rows[0])
            break
    else:
        raise AssertionError("No unique pending Chat after restart")
    d.find("original-chat-composer", "Preguntale a FARO", scroll=False)


def assert_start_closed(d):
    nodes = d.find("start-is-disabled", START, scroll=False)
    matches = [n for n in d.matching(nodes, START) if n.get("class") == "android.widget.Button"]
    assert len(matches) == 1 and matches[0].get("enabled") == "false", matches


def check_unknown(d, label):
    p0d.wait_text(d, label + "-generic-notice", NOTICE)
    assert_start_closed(d)
    capture(d, label + "-pending")
    d.click(label + "-explicit-consult", QUERY, scroll=False)
    p0d.wait_text(d, label + "-unknown", UNKNOWN)
    assert_start_closed(d)
    capture(d, label + "-unknown")


def run_case(key, line, method, committed):
    d = p0d.Device(Path(os.environ["P0D_EVIDENCE"]) / key)
    p0d.install(d)
    verify_apk(d, "pre")
    d.start()
    d.focus(APP, "first-focus", lambda dump, task: p0d.visible(dump, task, "fullscreen"))
    p0d.start_chat(d)
    finance(d)
    d.click("approve-review", "Confirmar gasto ficticio", scroll=False)
    d.find("approved", p0d.APPLY, scroll=False)
    initial = p0d.snapshot(d, "before-cut")
    chat, review, fingerprint, state, tx, receipt = initial["review"][0]
    assert state == "APPROVED" and tx is None and receipt is None
    assert initial["selected"] == [(chat,)]
    assert initial["attempts"] == initial["entries"] == initial["receipts"] == []
    assert initial["revision"] == [(1,)] and initial["witness_digest"] is None
    old_pid = d.pid()
    p0d.cut(d, old_pid, line, method)
    assert not d.shell("sh", "-c", "'pidof " + APP + " || true'")
    cold = p0d.snapshot(d, "after-process-death")
    row = cold["review"][0]
    assert row[:3] == (chat, review, fingerprint)
    assert row[3] in ("APPLYING", "RECOVERING_UNKNOWN") and row[4] and row[5] is None
    tx = row[4]
    state = "COMMITTED" if committed else "PREPARED"
    assert cold["attempts"] == [(tx, fingerprint, state)]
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
    d.focus(APP, "restarted-focus", lambda dump, task: p0d.visible(dump, task, "fullscreen"))
    new_pid = d.pid()
    assert new_pid != old_pid
    pending_chat(d)
    selected = p0d.snapshot(d, "selected-after-restart")
    assert selected["selected"] == [(chat,)]
    assert selected["review"] == cold["review"]
    check_unknown(d, "restored-chat")
    observed = p0d.snapshot(d, "after-chat-query")
    assert observed == selected, "Chat query must not reconcile or write Reality/Review"

    finance(d)
    if committed:
        t = p0d.wait_text(d, "finance-uncertain", "Resultado pendiente de verificar.")
        assert not any("Recibo confirmado:" in s for s in t)
        assert p0d.APPLY not in t
        d.click("explicit-recovery", p0d.RECOVER, scroll=False)
        t = p0d.wait_text(d, "finance-receipt", "Recibo confirmado: " + receipt)
        assert p0d.APPLY not in t and p0d.RECOVER not in t
        capture(d, "finance-confirmed")
    else:
        t = p0d.wait_text(d, "finance-no-proof", "No se confirmó ningún resultado.")
        assert p0d.APPLY not in t and p0d.RECOVER not in t
        assert not any("Recibo confirmado:" in s for s in t)

    # The real bottom navigation must preserve the exact selected Chat identity.
    d.click("return-to-chat", "Chat", scroll=False)
    d.find("returned-chat-composer", "Preguntale a FARO", scroll=False)
    after_finance = p0d.snapshot(d, "after-finance")
    assert all(after_finance[k] == cold[k] for k in cold if k not in ("review", "selected"))
    assert after_finance["selected"] == [(chat,)]
    if committed:
        assert after_finance["review"] == [(chat, review, fingerprint, "COMMITTED", tx, receipt)]
        d.click("query-original-receipt", QUERY, scroll=False)
        p0d.wait_text(d, "chat-original-receipt", "Recibo registrado en el Chat: " + receipt + ".")
        capture(d, "chat-confirmed")
    else:
        assert after_finance["review"] == cold["review"]
        check_unknown(d, "returned-chat")
    end = p0d.snapshot(d, "after-ui")
    assert end == after_finance
    verify_apk(d, "post")
    d.save("result.txt", f"PASS checkpoint={state} old_pid={old_pid} new_pid={new_pid}")


def test_m4c_prepared_chat_stays_closed():
    run_case("PREPARED", 134, "apply", False)


def test_m4c_committed_chat_recovers_original_receipt():
    run_case("COMMITTED", 173, "reconcileCommitted", True)
