"""Integrated ProductFirst DEV journey on a disposable Android API35 AVD."""
from hashlib import sha256
import json
import os
from pathlib import Path
import re
import sqlite3
import tempfile
import time

from scripts.v5.test_product_first_g5b_real_split_focus import (
    APP, BOUNDS, SETTINGS, Device as Emulator, visible,
)

OPEN = "Revisar ingreso ficticio DEV · ARS 12,34"
APPROVE = "Confirmar ingreso ficticio"
APPLY = "Registrar ingreso ficticio"
WORK = "no_backup/faro-product-first-dev-root"
PARENT = "no_backup/faro-p2-sql16-productfirst-"
GEN = sha256(b"p0b-product-income-sql16").hexdigest()
INCOME = PARENT + "income-write-v1/generations/generation-" + GEN
DRAFT = "prueba p0e continuidad"
STAMP = re.compile(r"Recibo confirmado: (receipt-[a-zA-Z0-9-]+)")


class Device(Emulator):
    def click(self, label, wanted, *, scroll=None):
        nodes = self.find(label, wanted, scroll=scroll)
        matched = self.matching(nodes, wanted)
        clickable = [n for n in matched if n.get("clickable") == "true" and n.get("enabled") == "true"]
        locations = boxes(clickable or matched)
        centers = {((l+r)//2, (t+b)//2) for l, t, r, b in locations}
        assert len(centers) == 1, (label, wanted, locations)
        self.tap(*next(iter(centers)))

    def scroll(self, n):
        x = self.width * 3 // 5
        top, bottom = self.height * 39 // 100, self.height * 73 // 100
        aa, bb = (bottom, top) if n % 7 < 5 else (top, bottom)
        self.shell("input", "swipe", str(x), str(aa), str(x), str(bb), "420")

    def containing(self, label, value, *, scroll=False, seconds=35):
        limit = time.monotonic() + seconds
        n = 0
        while time.monotonic() < limit:
            words = self.strings(self.ui(label))
            found = {word for word in words if value in word}
            if found:
                return found, words
            if scroll:
                self.scroll(n)
                n += 1
        raise AssertionError(f"{label}: did not render {value!r}; last={sorted(words)!r}")

    def passive(self, label, forbidden):
        words = self.strings(self.ui(label))
        assert not any(item in word for item in forbidden for word in words), (label, words)


def boxes(nodes):
    out = set()
    for node in nodes:
        match = BOUNDS.fullmatch(node.get("bounds", ""))
        assert match is not None
        l, t, r, b = map(int, match.groups())
        if r > l and b > t:
            out.add((l, t, r, b))
    return out


def readable(d, path):
    assert re.fullmatch(r"no_backup/[\w./-]+", path) and ".." not in path.split("/")
    return d.shell("run-as", APP, "sh", "-c", "'test -f " + path + " && echo yes || echo no'") == "yes"


def sql(d, path, queries):
    # ADB reads only the synthetic sandbox. SQLite is opened on a *local copy*.
    with tempfile.TemporaryDirectory() as folder:
        local = Path(folder) / "state.db"
        for suffix in ("", "-wal", "-shm", "-journal"):
            name = path + suffix
            if not suffix or readable(d, name):
                Path(str(local) + suffix).write_bytes(d.adb("exec-out", "run-as", APP, "cat", name))
        with sqlite3.connect(local.as_uri() + "?mode=ro", uri=True) as con:
            assert con.execute("PRAGMA quick_check").fetchall() == [("ok",)]
            return {key: con.execute(query).fetchall() for key, query in queries.items()}


def workspace(d):
    paths = d.shell("run-as", APP, "find", WORK, "-type", "f", "-name", "workspace.db").splitlines()
    active = []
    for path in paths:
        assert path.startswith(WORK + "/")
        state = sql(d, path, {
            "active": "SELECT active_id FROM workspace_meta WHERE singleton=1",
            "recents": "SELECT id,title FROM workspace_conversation WHERE pinned=0 AND archived=0 ORDER BY activity_ms DESC,id",
            "drafts": "SELECT conversation_id,text FROM workspace_draft WHERE length(text)>0 ORDER BY 1",
            "review": "SELECT conversation_id,review_id,fingerprint,state,transaction_id,receipt_id FROM workspace_plan_review ORDER BY review_id",
        })
        if state["active"] and state["active"][0][0] is not None:
            active.append(state)
    [state] = active
    assert len(state["active"]) == 1
    return state


def ledger(d, name):
    state = sql(d, INCOME + "/reality.db", {
        "attempts": "SELECT transaction_id,plan_fingerprint,state FROM apply_attempt ORDER BY 1",
        "receipts": "SELECT receipt_id,transaction_id,plan_fingerprint FROM execution_receipt ORDER BY 1",
        "revision": "SELECT revision FROM finance_state",
        "entries": "SELECT entry_id,account_id,kind,currency_code,amount_minor FROM finance_entry ORDER BY 1",
        "untouched": "SELECT (SELECT count(*) FROM finance_transfer), (SELECT count(*) FROM finance_budget_limit), (SELECT count(*) FROM reality_outbox)",
    })
    state["review"] = workspace(d)["review"]
    d.save(name + "-sqlite.json", json.dumps(state, indent=2))
    return state


def verify_read_images(d, name):
    paths = [PARENT + scope + "-read-v1" for scope in ("matter", "obligation", "finance")]
    report = {}
    for path in paths:
        command = "find " + path + " -type f -name '*.db' -exec sha256sum {} +"
        hashes = sorted(d.shell("run-as", APP, "sh", "-c", "'" + command + "'").splitlines())
        assert len(hashes) >= 5 and all(re.fullmatch(r"[0-9a-f]{64}\s+" + re.escape(path) + r"/[\w./-]+", x)
                                        for x in hashes)
        report[path] = hashes
    roots = d.shell("run-as", APP, "ls", "-1", "no_backup").splitlines()
    assert not any(re.search(r"-(expense|finance|account|transfer)-write-v1$", x) for x in roots)
    d.save(name + "-read-roots.json", json.dumps(report, indent=2))
    return report


def select_chat(d, name, chat):
    rows = workspace(d)["recents"]
    assert 1 <= len(rows) <= 3 and all(title == "Nuevo chat" for _, title in rows)
    index = [ident for ident, _ in rows].index(chat)
    d.click(name + "-drawer-open", "Abrir menú")
    nodes = d.find(name + "-drawer", "Nuevo chat")
    options = sorted(boxes([n for n in d.matching(nodes, "Nuevo chat")
                            if n.get("clickable") == "true" and n.get("enabled") == "true"]), key=lambda box: box[1])
    assert len(options) == len(rows), (options, rows)
    l, t, r, b = options[index]
    d.tap((l+r)//2, (t+b)//2)
    d.find(name + "-composer", "Preguntale a FARO", scroll=False)
    state = workspace(d)
    assert state["active"] == [(chat,)] and (chat, DRAFT) in state["drafts"], state


def receipt(d, name):
    observed, words = d.containing(name, "Recibo confirmado:", scroll=True)
    ids = {m.group(1) for s in observed for m in STAMP.finditer(s)}
    [value] = ids
    assert APPLY not in words
    return value


def test_productfirst_integrated_journey_one_receipt_after_restart():
    d = Device(Path(os.environ["P0E_EVIDENCE"]))
    apk = Path(os.environ["P0E_APK"])
    assert apk.is_file()
    assert d.shell("pm", "list", "packages", APP) == "", "fresh AVD required"
    d.adb("install", str(apk))
    installed = d.shell("pm", "path", APP)
    assert re.fullmatch(r"package:/[\w./~=-]+/base\.apk", installed), installed
    apk_hash = sha256(apk.read_bytes()).hexdigest()
    assert apk_hash == d.shell("sha256sum", installed.removeprefix("package:")).split()[0]
    d.save("installed-sha256.txt", apk_hash)
    d.start()
    d.focus(APP, "initial-fullscreen", lambda dump, task: visible(dump, task, "fullscreen"))
    d.click("start-chat", "Empezar una conversación")
    d.click("draft-editor", "Preguntale a FARO", scroll=False)
    d.shell("input", "text", DRAFT.replace(" ", "%s"))
    d.find("draft-input", DRAFT)
    d.click("save-draft", "Guardar borrador", scroll=False)
    d.find("draft-ack", "Borrador guardado en este dispositivo.", scroll=False)
    state = workspace(d)
    [(chat,)] = state["active"]
    assert state["drafts"] == [(chat, DRAFT)]
    d.save("original-chat.json", json.dumps(state, indent=2))

    d.open_section("Inicio")
    d.passive("home-before-gesture", ("Asunto vencido:", "Abrir Asunto demo"))
    d.click("radar-matter-gesture", "Consultar Asuntos en Inicio", scroll=False)
    d.find("radar-first-finding", "Asunto vencido: Asunto demo 1", scroll=False)
    d.click("open-exact-matter", "Abrir Asunto demo 1", scroll=False)
    d.find("matter-read-gate", "Consultar Radar de este asunto", scroll=False)
    d.passive("matter-before-consent", ("Asunto seleccionado:",))
    d.click("matter-explicit-consent", "Consultar Radar de este asunto", scroll=False)
    _, matter_words = d.containing("matter-exact", "Asunto seleccionado: Asunto demo 1", scroll=True)
    assert not any("Asunto seleccionado: Asunto demo 2" in s for s in matter_words)

    d.open_section("Finanzas")
    d.click("finance-ars", "Consultar cuenta demo ARS", scroll=False)
    d.click("list-obligations", "Consultar obligaciones de este período", scroll=False)
    d.click("open-obligation", "Abrir obligación p0a-ars-current", scroll=False)
    shown, _ = d.containing("exact-obligation", "Importe ARS 12,34", scroll=True)
    assert any("p0a-ars-current" in s and "p003a-caja-ars · ARS" in s for s in shown)
    old_hashes = verify_read_images(d, "before-income")

    # Transfer focus to a real second Android activity; don't fake app callbacks.
    d.shell("am", "start", "-W", "-a", "android.settings.SETTINGS")
    d.focus(SETTINGS, "settings-focus", lambda dump, task: visible(dump, task, "fullscreen"))
    d.start()
    d.focus(APP, "after-focus-loss", lambda dump, task: visible(dump, task, "fullscreen"))
    d.open_section("Finanzas")
    d.find("finance-returned", "Elegí una cuenta para consultar.")
    d.passive("after-focus-loss-no-disclosure", ("p0a-ars-current", "Recibo confirmado:", "Asunto seleccionado:"))
    assert workspace(d)["active"] == [(chat,)]

    d.click("income-review", OPEN, scroll=False)
    d.click("income-approve", APPROVE, scroll=False)
    d.find("income-approved", APPLY, scroll=False)
    approved = ledger(d, "before-apply")
    [(chat0, review, fingerprint, phase, tx, rid)] = approved["review"]
    assert chat0 == chat and phase == "APPROVED" and tx is None and rid is None
    assert approved["revision"] == [(1,)] and not approved["entries"] and not approved["receipts"] and not approved["attempts"]
    d.click("apply-once", APPLY, scroll=False)
    expected = receipt(d, "receipt-in-ui")
    done = ledger(d, "committed")
    [(ct, cr, cf, cs, tx, rr)] = done["review"]
    assert (ct, cr, cf, cs, rr) == (chat, review, fingerprint, "COMMITTED", expected)
    assert done["revision"] == [(2,)] and done["attempts"] == [(tx, fingerprint, "COMMITTED")]
    assert done["receipts"] == [(expected, tx, fingerprint)]
    assert done["entries"] == [("p0b-single-income", "p0b-fixture-ars", "INCOME", "ARS", 1234)]
    assert done["untouched"] == [(0,0,0)]
    assert verify_read_images(d, "after-income") == old_hashes

    d.click("other-chat-drawer-open", "Abrir menú")
    d.click("create-other-chat", "Crear una conversación nueva", scroll=False)
    d.find("other-chat-composer", "Preguntale a FARO", scroll=False)
    [(other,)] = workspace(d)["active"]
    assert other != chat
    d.passive("other-chat-no-disclosure", ("Asunto seleccionado:", "Recibo confirmado:", "p0a-ars-current"))
    d.open_section("Finanzas")
    d.click("wrong-chat-review", OPEN, scroll=False)
    _, words = d.containing("wrong-chat-rejected", "No se confirmó ningún resultado.", scroll=True)
    assert not any("Recibo confirmado:" in x for x in words) and APPLY not in words
    assert ledger(d, "after-other-chat") == done

    old = d.pid()
    d.shell("am", "force-stop", "--user", "0", APP)
    assert not d.shell("sh", "-c", "'pidof " + APP + " || true'")
    d.start()
    d.focus(APP, "cold-restarted", lambda dump, task: visible(dump, task, "fullscreen"))
    new = d.pid()
    assert new != old
    select_chat(d, "reauthorized-original", chat)
    d.open_section("Finanzas")
    d.passive("before-receipt-gesture", ("Recibo confirmado:", "p0a-ars-current", "Asunto seleccionado:"))
    d.click("read-original-income-receipt", OPEN, scroll=False)
    assert receipt(d, "receipt-after-cold-restart") == expected
    assert ledger(d, "after-cold-restart") == done
    assert verify_read_images(d, "after-cold-restart") == old_hashes
    assert d.shell("sha256sum", installed.removeprefix("package:")).split()[0] == apk_hash
    d.save("integrated-result.json", json.dumps({
        "chat": chat, "other_chat": other, "before_pid": old, "after_pid": new,
        "receipt": expected, "tx": tx, "verified_material_entries": 1, "repeated_apply": False,
    }, indent=2))
