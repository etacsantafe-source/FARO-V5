"""Black-box W11 checks on the frozen synthetic companion APK, emulator only."""
from dataclasses import dataclass
from hashlib import sha256
from pathlib import Path
from tempfile import TemporaryDirectory
from xml.etree import ElementTree as ET
from zipfile import ZipFile
import json
import os
import re
import sqlite3
import struct
import subprocess
import time
import unicodedata

import pytest

# The pinned acceptance lane defaults to its original immutable artifact. A code
# regression build supplies its authoritative CI SHA computed before any install.
APK_SHA = os.getenv("FARO_W11_A3_EXPECTED_SHA256",
                    "a219cd62c64a61476d03151a189f69d40169c1edfd883315dc89f96d130ff4af")
assert re.fullmatch(r"[0-9a-f]{64}", APK_SHA)
APP = "ar.com.faro.alpha.w11g15dev"
ACTIVITY = APP + "/ar.com.faro.v5.app.FaroV5V2CoreDevActivity"
REVIEW = "no_backup/faro-p2-sql16-w10-synthetic-review-v1"
EVIDENCE = Path("w11-a3-evidence")
FONT = ("1.0", "2.0")


@dataclass(frozen=True)
class Flow:
    section: str
    grant: str
    review: str
    approve: str
    apply: str
    grant_read: str
    read: str
    receipt: str


FLOWS = (
    Flow("SmartCompra", "Autorizar guardado de receta sintética", "Revisar receta sintética",
         "Aprobar receta sintética", "Aplicar receta sintética", "Autorizar consulta del recibo sintético",
         "Consultar recibo de receta sintética", "Recibo verificado:"),
    Flow("Objetivos", "Autorizar alta de objetivo sintético", "Revisar objetivo sintético",
         "Aprobar objetivo sintético", "Aplicar objetivo sintético", "Autorizar consulta del recibo de Objetivos",
         "Consultar recibo de Objetivos", "Recibo de Objetivos verificado:"),
    Flow("Asuntos", "Autorizar alta de asunto sintético", "Revisar asunto sintético",
         "Aprobar asunto sintético", "Aplicar asunto sintético", "Autorizar consulta del recibo de Asuntos",
         "Consultar recibo de Asuntos", "Recibo de Asuntos verificado:"),
    Flow("Finanzas", "Autorizar límite de presupuesto sintético", "Revisar límite sintético",
         "Aprobar límite sintético", "Aplicar límite sintético", "Autorizar consulta del recibo de Finanzas",
         "Consultar recibo de Finanzas", "Recibo de Finanzas verificado:"),
)


def label(s):
    return " ".join("".join(c for c in s if unicodedata.category(c) != "Cf").split()).casefold()


def digest(data):
    return sha256(data).hexdigest()


def record_pointer(raw, filename_sequence, expected_target, expected_sequence):
    magic, version, size = struct.unpack_from(">III", raw)
    assert magic == 0x4641524F and version == 1 and 1 <= size <= 32768
    data = raw[12:12 + size]
    assert len(raw) == 12 + size + 32 and sha256(data).digest() == raw[12 + size:]
    seq, text_length = struct.unpack_from(">qH", data)
    assert len(data) == 10 + text_length and seq == filename_sequence == expected_sequence
    target = data[10:].decode("ascii")
    assert target == expected_target
    return seq, target


class Device:
    def __init__(self):
        EVIDENCE.mkdir(exist_ok=True)
        serials = subprocess.check_output(["adb", "devices"], text=True).splitlines()
        connected = [line.split()[0] for line in serials if line.strip().endswith("\tdevice")]
        assert len(connected) == 1 and re.fullmatch(r"emulator-\d+", connected[0]), serials
        self.serial = connected[0]
        size = self.shell("wm", "size")
        w, h = re.findall(r"(\d+)x(\d+)", size)[-1]
        self.width, self.height = sorted((int(w), int(h)))

    def call(self, *argv, check=True):
        return subprocess.run(["adb", "-s", self.serial, *argv], capture_output=True, check=check, timeout=45)

    def shell(self, *argv, check=True):
        return self.call("shell", *argv, check=check).stdout.decode().strip()

    def pid(self):
        result = self.call("shell", "pidof", APP, check=False)
        assert result.returncode in (0, 1) and not result.stderr.strip(), result
        value = result.stdout.decode().strip()
        assert not value or value.isdigit(), value
        return value

    def stop(self):
        self.shell("am", "force-stop", APP)
        for _ in range(10):
            if not self.pid():
                return
            time.sleep(0.25)
        raise AssertionError("target process survived force-stop")

    def start(self):
        output = self.shell("am", "start", "-W", "-n", ACTIVITY)
        assert "Status: ok" in output and APP + "/" in output, output
        assert self.pid()

    def font(self, value):
        assert value in FONT
        self.shell("settings", "put", "system", "font_scale", value)
        assert self.shell("settings", "get", "system", "font_scale") == value

    def read_own_file(self, path, optional=False):
        assert path.startswith(REVIEW + "/") and ".." not in path
        m = self.call("exec-out", "run-as", APP, "cat", path, check=False)
        if optional and m.returncode != 0 and b"No such file" in m.stderr + m.stdout:
            return None
        m.check_returncode()
        return m.stdout

    def dump(self, name="last"):
        p = "/sdcard/w11-a3-window.xml"
        for _ in range(3):
            self.shell("rm", "-f", p)
            status = self.call("shell", "uiautomator", "dump", p, check=False)
            if status.returncode or b"ERROR" in status.stdout + status.stderr:
                time.sleep(0.5)
                continue
            raw = self.call("exec-out", "cat", p).stdout
            root = ET.fromstring(raw)
            assert root.tag == "hierarchy"
            (EVIDENCE / (name + ".xml")).write_bytes(raw)
            return root
        raise AssertionError("UIAutomator never captured a fresh Android window")

    def find(self, root, text, prefix=False, interact=False):
        expected = label(text)
        parent = {child: node for node in root.iter() for child in node}
        out = []
        for node in root.iter("node"):
            if node.get("package") != APP:
                continue
            values = [node.get("text", ""), node.get("content-desc", "")]
            if not any(label(s).startswith(expected) if prefix else label(s) == expected for s in values):
                continue
            if not interact:
                out.append(node)
                continue
            target = node
            while target.get("package") == APP:
                if target.get("clickable") == "true" and target.get("enabled") == "true":
                    if target not in out:
                        out.append(target)
                    break
                target = parent.get(target)
                if target is None:
                    break
        assert len(out) <= 1, f"ambiguous UI target {text!r}"
        return out[0] if out else None

    def scroll(self, down):
        x = self.width // 2
        lo, hi = self.height * 7 // 10, self.height * 3 // 10
        self.shell("input", "swipe", str(x), str(lo if down else hi), str(x), str(hi if down else lo), "400")

    def wait(self, text, prefix=False, interact=False, scroll=False):
        for i in range(13 if scroll else 9):
            root = self.dump()
            node = self.find(root, text, prefix=prefix, interact=interact)
            if node is not None:
                return node
            if scroll and i < 12:
                self.scroll(i < 6)
            else:
                time.sleep(0.25)
        raise AssertionError(f"UI target not found: {text}")

    def tap_node(self, node):
        bounds = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
        assert bounds
        x0, y0, x1, y1 = map(int, bounds.groups())
        assert x1 > x0 and y1 > y0
        self.shell("input", "tap", str((x0 + x1) // 2), str((y0 + y1) // 2))

    def tap(self, text, scroll=True):
        self.tap_node(self.wait(text, interact=True, scroll=scroll))

    def section(self, text):
        if self.find(self.dump(), "Abrir menú", interact=True) is None:
            self.wait("Abrir menú", interact=True)
        self.tap("Abrir menú", scroll=False)
        self.tap(text)

    def open_chat(self):
        node = self.find(self.dump(), "Abrir Chat local de desarrollo", interact=True)
        if node is not None:
            self.tap_node(node)
        else:
            self.tap("Abrir Chat local de desarrollo")
        self.wait("Abrir menú", interact=True)

    def read_receipt(self, flow, snapshot):
        self.tap(flow.grant_read)
        self.tap(flow.read)
        node = self.wait(flow.receipt, prefix=True, scroll=True)
        value = node.get("text", "").strip()
        assert label(value).startswith(label(flow.receipt))
        self.dump(snapshot)
        return value

    def verify_installed(self):
        path = self.shell("pm", "path", APP)
        assert re.fullmatch(r"package:/data/app/[A-Za-z0-9_=/~.\-]+/base\.apk", path), path
        with TemporaryDirectory() as temp:
            target = Path(temp) / "base.apk"
            self.call("pull", path.removeprefix("package:"), str(target))
            assert digest(target.read_bytes()) == APK_SHA


def snapshot(d, target, seq):
    assert not d.pid(), "read-only snapshot requires stopped application"
    active_dir = REVIEW + "/bootstrap/active"
    candidates = [
        (int(m[1]), name) for name in d.shell("run-as", APP, "ls", "-1", active_dir).splitlines()
        if (m := re.fullmatch(r"active-(\d{20})\.bin", name))
    ]
    actual_seq, name = max(candidates)
    raw = d.read_own_file(active_dir + "/" + name)
    record_pointer(raw, actual_seq, target, seq)
    path = REVIEW + "/generations/generation-" + digest(target.encode()) + "/reality.db"
    with TemporaryDirectory() as temp:
        dest = Path(temp) / "reality.db"
        dest.write_bytes(d.read_own_file(path))
        wal = d.read_own_file(path + "-wal", optional=True)
        if wal is not None:
            Path(str(dest) + "-wal").write_bytes(wal)
        with sqlite3.connect(dest.as_uri() + "?mode=ro", uri=True) as conn:
            conn.execute("pragma query_only = on")
            rows = conn.execute(
                "select a.transaction_id, a.state, r.receipt_id from apply_attempt a "
                "left join execution_receipt r on a.transaction_id=r.transaction_id "
                "order by a.transaction_id"
            ).fetchall()
            unrelated = dict(
                (n, conn.execute("select count(*) from " + n).fetchone()[0])
                for n in ("finance_account", "finance_entry", "household_stock_consumption_event", "reality_outbox")
            )
    return digest(raw), rows, unrelated


@pytest.fixture(scope="module")
def exact_installation():
    apk = Path(os.environ["FARO_W11_A3_APK"])
    assert digest(apk.read_bytes()) == APK_SHA
    with ZipFile(apk) as bundle:
        content = bundle.read("assets/faro-w10-synthetic-review-enrollment.properties").decode("ascii")
    target, = re.findall(r"^target=([A-Za-z0-9._-]+)$", content, re.M)
    seq, = re.findall(r"^sequence=(\d+)$", content, re.M)
    d = Device()
    assert d.shell("getprop", "ro.build.version.sdk") == "35"
    d.shell("cmd", "connectivity", "airplane-mode", "enable")
    d.shell("svc", "wifi", "disable")
    d.shell("svc", "data", "disable")
    assert d.shell("settings", "get", "global", "airplane_mode_on") == "1"
    assert not d.shell("pm", "path", APP, check=False), "test requires a fresh install"
    assert b"Success" in d.call("install", str(apk)).stdout
    d.verify_installed()
    d.font("1.0")
    d.start()
    d.tap("Preparar o verificar copia SQL16 sintética")
    d.wait("Copia SQL16 sintética verificada. Sin permisos de lectura.", scroll=True)
    d.tap("Preparar o verificar copia sintética de Review")
    d.wait("Copia de Review verificada. No concede permisos de owners.", scroll=True)
    d.stop()
    baseline = snapshot(d, target, int(seq))
    d.start()
    d.open_chat()
    return d, target, int(seq), baseline


def test_four_original_receipts_survive_true_process_restart(exact_installation):
    d, target, seq, baseline = exact_installation
    assert not baseline[1], "expected fresh Review root without prior operations"
    receipts = []
    for flow in FLOWS:
        d.section(flow.section)
        d.wait(flow.grant, interact=True, scroll=True)
        xml = d.dump()
        assert d.find(xml, flow.apply, interact=True) is None
        assert d.find(xml, flow.receipt, prefix=True) is None
        for action in (flow.grant, flow.review, flow.approve, flow.apply):
            d.tap(action)
        node = d.wait(flow.receipt, prefix=True, scroll=True)
        receipts.append(node.get("text", "").strip())
        assert target in receipts[-1]
    assert len({r.split(": ", 1)[1].splitlines()[0] for r in receipts}) == 4
    old_pid = d.pid()
    assert old_pid
    d.stop()
    stopped = snapshot(d, target, seq)
    assert stopped[0] == baseline[0] and len(stopped[1]) == 4 and stopped[2] == baseline[2]
    assert all(state == "COMMITTED" and receipt for _, state, receipt in stopped[1])
    d.start()
    new_pid = d.pid()
    assert new_pid and new_pid != old_pid
    d.open_chat()
    for i, flow in enumerate(FLOWS):
        d.section(flow.section)
        d.wait(flow.grant_read, interact=True, scroll=True)
        pre_grant = d.dump(f"{i}-pre-fresh-grant")
        assert d.find(pre_grant, flow.apply, interact=True) is None
        assert d.find(pre_grant, flow.receipt, prefix=True) is None
        assert d.read_receipt(flow, f"{i}-after-real-restart") == receipts[i]
    d.stop()
    assert snapshot(d, target, seq) == stopped
    d.verify_installed()
    (EVIDENCE / "restart-proof.json").write_text(json.dumps(dict(
        source_apk_sha256=APK_SHA, old_pid=old_pid, new_pid=new_pid, api=35,
        attempts=4, receipts=4, generation=target, pointer_sha256=stopped[0],
    ), indent=2))


def test_home_background_revokes_grant_and_chat_keyboard_at_font_200(exact_installation):
    d, _, _, _ = exact_installation
    d.stop()
    d.font("2.0")
    d.start()
    d.open_chat()
    pair = FLOWS[1]
    d.section(pair.section)
    d.tap(pair.grant_read)
    d.wait(pair.read, interact=True, scroll=True)
    old_pid = d.pid()
    d.shell("input", "keyevent", "KEYCODE_HOME")
    for _ in range(8):
        away = d.dump("home-away")
        if not any(n.get("package") == APP and n.get("clickable") == "true" for n in away.iter("node")):
            break
    else:
        raise AssertionError("HOME did not move the app out of foreground")
    d.start()
    assert d.pid() == old_pid
    view = d.dump()
    if d.find(view, "Abrir Chat local de desarrollo", interact=True) is not None:
        d.open_chat()
    if d.find(d.dump(), pair.grant_read, interact=True) is None:
        d.section(pair.section)
    d.wait(pair.grant_read, interact=True, scroll=True)
    revoked = d.dump("objects-grant-revoked")
    assert d.find(revoked, pair.read, interact=True) is None
    assert d.find(revoked, pair.receipt, prefix=True) is None
    d.tap("Abrir menú", scroll=False)
    d.tap("Crear una conversación nueva", scroll=False)
    # The disposable emulator may advertise a hardware keyboard; test its real soft IME.
    d.shell("settings", "put", "secure", "show_ime_with_hard_keyboard", "1")
    for _ in range(8):
        chat = d.dump()
        editors = [
            n for n in chat.iter("node")
            if n.get("package") == APP and n.get("class") == "android.widget.EditText"
            and n.get("enabled") == "true" and n.get("clickable") == "true"
            and any(label(child.get("text", "")) == label("Preguntale a FARO") for child in n.iter("node"))
        ]
        if len(editors) == 1:
            d.tap_node(editors[0])
            break
        d.scroll(True)
    else:
        raise AssertionError("Chat editor not reachable at font 200%")
    ime = ""
    for _ in range(8):
        ime = d.shell("dumpsys", "input_method")
        if "mInputShown=true" in ime:
            break
        time.sleep(0.5)
    else:
        raise AssertionError("System keyboard did not show")
    d.shell("input", "text", "W11-DEV")
    d.wait("W11-DEV")
    d.dump("chat-editor-keyboard-font200")
    d.shell("input", "keyevent", "KEYCODE_BACK")
    d.verify_installed()
