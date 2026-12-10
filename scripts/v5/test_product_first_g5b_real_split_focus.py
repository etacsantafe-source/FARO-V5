"""External UI acceptance on an isolated API35 emulator; never on a phone."""
import os
from pathlib import Path
import re
import subprocess
import time
from xml.etree import ElementTree as ET

import pytest

APP = "ar.com.faro.alpha.productfirstdev"
ACTIVITY = APP + "/ar.com.faro.v5.app.FaroV5ProductFirstDevActivity"
SETTINGS = "com.android.settings"
AVD_LAUNCHER = "com.google.android.apps.nexuslauncher"
TOP = re.compile(r"(?:topResumedActivity|mTopResumedActivity)\s*[:=].*?\s([\w.]+)/[^\s}]+.*?\bt(\d+)\b")
TASK = re.compile(r"\bTask\{[^}]*?#(\d+)\b")
BOUNDS = re.compile(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]")


def visible(dump, ident, mode):
    return any(TASK.search(line) and TASK.search(line)[1] == ident
               and re.search(r"\b(?:mode|windowingMode)=" + mode + r"\b", line)
               and "visible=true" in line for line in dump.splitlines())


class Device:
    def __init__(self, out):
        self.out = out
        out.mkdir(parents=True, exist_ok=True)
        serial = subprocess.check_output(["adb", "get-serialno"], text=True, timeout=15).strip()
        assert re.fullmatch(r"emulator-\d+", serial), "disposable emulator required"
        self.prefix = ["adb", "-s", serial]
        assert self.shell("getprop", "ro.build.version.sdk") == "35"
        assert self.shell("settings", "get", "system", "font_scale") == "2.0"
        assert self.shell("settings", "get", "global", "airplane_mode_on") == "1"
        assert self.shell("settings", "get", "global", "wifi_on") == "0"
        screen = re.findall(r"(\d+)x(\d+)", self.shell("wm", "size"))
        self.width, self.height = map(int, screen[-1])
        assert self.height > self.width, "portrait split fixture required"

    def adb(self, *args):
        proc = subprocess.run(self.prefix + list(args), capture_output=True, timeout=40)
        assert proc.returncode == 0, proc.stderr.decode(errors="replace")
        return proc.stdout

    def shell(self, *args):
        return self.adb("shell", *args).decode(errors="replace").strip()

    def save(self, name, value):
        (self.out / name).write_text(value + "\n", encoding="utf-8")

    def start(self):
        self.shell("am", "start", "-W", "-n", ACTIVITY)

    def focus(self, package, label, require=None):
        deadline = time.monotonic() + 35
        restarted_launcher = False
        while time.monotonic() < deadline:
            tasks = self.shell("dumpsys", "activity", "activities")
            windows = self.shell("dumpsys", "window", "displays")
            self.save(label + "-tasks.txt", tasks)
            self.save(label + "-windows.txt", windows)
            if label == "initial-fullscreen" and not restarted_launcher and any(
                    "mCurrentFocus=" in line and f"Application Not Responding: {AVD_LAUNCHER}" in line
                    for line in windows.splitlines()):
                # Only on our verified API35 AVD; do not disable the split organizer
                # or accept top-resumed as a substitute for effective window focus.
                self.save("avd-launcher-anr.txt", windows)
                self.shell("am", "force-stop", "--user", "0", AVD_LAUNCHER)
                self.start()
                restarted_launcher = True
                continue
            tops = TOP.findall(tasks)
            focused = any(package + "/" in line for line in windows.splitlines()
                          if "mCurrentFocus=" in line)
            for top, ident in tops:
                if top == package and focused and (require is None or require(tasks, ident)):
                    return ident
            time.sleep(0.6)
        raise AssertionError("Effective focus and topology not demonstrated: " + label)

    def split(self, subcommand, *args):
        return self.shell("dumpsys", "activity", "service", "SystemUIService",
                          "WMShell", "splitscreen", subcommand, *args)

    def pid(self):
        pid = self.shell("pidof", APP)
        assert re.fullmatch(r"\d+", pid), pid
        return pid

    def tap(self, x, y):
        self.shell("input", "tap", str(x), str(y))

    def stage(self, bottom):
        # Neutral margin; each stage transition is independently confirmed below.
        self.tap(max(8, self.width // 40), self.height * (3 if bottom else 1) // 4)

    def ui(self, label):
        self.shell("rm", "-f", "/sdcard/faro-g5b.xml")
        self.shell("uiautomator", "dump", "/sdcard/faro-g5b.xml")
        xml = self.adb("exec-out", "cat", "/sdcard/faro-g5b.xml")
        (self.out / (label + ".xml")).write_bytes(xml)
        return [n for n in ET.fromstring(xml).iter("node") if n.get("package") == APP]

    @staticmethod
    def strings(nodes):
        return {n.get(k, "") for n in nodes for k in ("text", "content-desc")}

    @staticmethod
    def matching(nodes, wanted):
        folded = " ".join(wanted.split()).casefold()
        return [n for n in nodes if any(" ".join(n.get(k, "").split()).casefold() == folded
                                       for k in ("text", "content-desc"))]

    def find(self, label, wanted, *, scroll=None):
        deadline = time.monotonic() + 44
        scans = 0
        while time.monotonic() < deadline:
            nodes = self.ui(label)
            if self.matching(nodes, wanted):
                return nodes
            if scroll is not None and nodes:
                x = self.width * 3 // 5
                top, bottom = (self.height * 17 // 100, self.height * 44 // 100) if scroll else (
                    self.height * 30 // 100, self.height * 83 // 100)
                # Start by searching down, then scan back around a clipped anchor.
                start, end = (bottom, top) if scans % 8 < 4 else (top, bottom)
                self.shell("input", "swipe", str(x), str(start), str(x), str(end), "430")
                scans += 1
        raise AssertionError(f"{label}: missing {wanted!r}")

    def click(self, label, wanted, *, scroll=None):
        nodes = self.find(label, wanted, scroll=scroll)
        matches = {n.get("bounds") for n in self.matching(nodes, wanted)}
        assert len(matches) == 1, (wanted, matches)
        bounds = BOUNDS.fullmatch(next(iter(matches)) or "")
        assert bounds, wanted
        l, t, r, b = map(int, bounds.groups())
        assert r > l and b > t, wanted
        action_time = time.monotonic()
        self.tap((l + r) // 2, (t + b) // 2)
        return action_time

    def open_section(self, name):
        self.click("open-menu", "Abrir menú")
        self.click("open-section", name)

    def roots(self, label, selected=None):
        # Only inspect the known synthetic read roots under the exact test package.
        roots = self.shell("run-as", APP, "ls", "-1", "no_backup")
        self.save(label + "-roots.txt", roots)
        assert not any(re.fullmatch(r"faro-p2-sql16-productfirst-.*-write-v1", name)
                       for name in roots.splitlines())
        if selected is None:
            return roots.splitlines()
        path = "no_backup/faro-p2-sql16-productfirst-" + selected + "-read-v1"
        command = "find " + path + " -type f -name '*.db' -exec sha256sum {} +"
        hashes = sorted(self.shell("run-as", APP, "sh", "-c", "'" + command + "'").splitlines())
        assert len(hashes) >= 5 and all(re.match(r"^[a-f0-9]{64}\s", line) for line in hashes), hashes
        self.save(label + "-db-sha256.txt", "\n".join(hashes))
        return hashes


def exercise(key, section, query, disclosure, passive, extra):
    d = Device(Path(os.environ["G5B_EVIDENCE"]) / key)
    assert d.shell("am", "supports-split-screen-multi-window").lower() == "true"
    d.shell("am", "force-stop", SETTINGS)
    d.shell("am", "force-stop", APP)
    d.start()
    faro = d.focus(APP, "initial-fullscreen", lambda dump, task: visible(dump, task, "fullscreen"))
    d.shell("am", "start", "-W", "-a", "android.settings.SETTINGS")
    settings = d.focus(SETTINGS, "settings-fullscreen")
    assert settings != faro
    d.start()
    assert d.focus(APP, "before-split") == faro
    d.save("split-command.txt", d.split("moveToSideStage", settings, "1"))

    def pair(dump, _):
        return visible(dump, faro, "multi-window") and visible(dump, settings, "multi-window")

    # WMShell initially grants focus to one of the stages. Explicitly shift to
    # FARO before making the genuine read, without putting it in the background.
    deadline = time.monotonic() + 28
    while not pair(d.shell("dumpsys", "activity", "activities"), faro):
        assert time.monotonic() < deadline, "two visible split tasks not demonstrated"
        time.sleep(0.6)
    d.stage(False)
    assert d.focus(APP, "split-faro-before-gesture", pair) == faro
    d.open_section(section)
    initial = d.find("split-idle", passive, scroll=True)
    assert disclosure not in d.strings(initial)
    assert "faro-p2-sql16-productfirst-" + key + "-read-v1" not in d.roots("before-gesture")
    acted_at = d.click("split-explicit-gesture", query, scroll=True)
    if extra:
        d.find("split-positive-extra", extra, scroll=True)
    positive = d.find("split-positive", disclosure, scroll=True)
    texts = d.strings(positive)
    if key == "finance":
        assert not any(text.startswith("Saldo al corte: USD") for text in texts)
    before = d.roots("after-read", key)
    pid = d.pid()

    d.stage(True)
    assert d.focus(SETTINGS, "split-faro-visible-settings-focused", pair) == settings
    assert d.pid() == pid
    elapsed = time.monotonic() - acted_at
    ttl = 60 if key == "objective" else 30
    d.save("focus-loss-timing.txt", f"elapsed={elapsed:.3f} ttl={ttl}")
    assert elapsed < ttl - 3, "read could already expire by time alone"
    (d.out / "split-away.png").write_bytes(d.adb("exec-out", "screencap", "-p"))
    away = d.ui("split-away")
    assert disclosure not in d.strings(away), "visible FARO disclosed read data while unfocused"
    d.save("unfocused-ui-coverage.txt", "FARO present in UI dump" if away else "UI dump only from focused window; see screenshot")

    d.stage(False)
    assert d.focus(APP, "split-faro-refocused", pair) == faro
    assert d.pid() == pid
    first_return = d.ui("split-immediate-return")
    assert disclosure not in d.strings(first_return)
    redacted = d.find("split-refocus-redacted", passive, scroll=True)
    assert disclosure not in d.strings(redacted)
    if extra:
        assert extra not in d.strings(first_return) | d.strings(redacted)
    d.save("exit-split-command.txt", d.split("exitSplitScreen", faro))
    assert d.focus(APP, "returned-fullscreen",
                   lambda dump, task: task == faro and visible(dump, faro, "fullscreen")) == faro
    assert d.pid() == pid
    fullscreen = d.ui("fullscreen-return-initial-ui")
    assert disclosure not in d.strings(fullscreen)
    if d.matching(fullscreen, "Chat") and d.matching(fullscreen, "Tu espacio para conversar con FARO"):
        # Exiting system split can recreate the destination shell on Chat without
        # replacing the task or the process. Navigation is not a read gesture.
        d.open_section(section)
    restored = d.find("fullscreen-before-new-touch", passive, scroll=False)
    assert disclosure not in d.strings(restored)
    if extra:
        assert extra not in d.strings(fullscreen) | d.strings(restored)
    assert d.focus(APP, "fullscreen-after-navigation",
                   lambda dump, task: task == faro and visible(dump, faro, "fullscreen")) == faro
    assert d.pid() == pid
    assert d.roots("after-fullscreen", key) == before
    d.click("fresh-explicit-gesture", query, scroll=False)
    d.find("fullscreen-fresh-positive", disclosure, scroll=False)
    assert d.roots("after-fresh-read", key) == before
    d.save("result.txt", f"PASS task={faro} settings_task={settings} pid={pid}")


@pytest.mark.parametrize(("key", "section", "query", "disclosure", "passive", "extra"), [
    pytest.param("objective", "Inicio", "Consultar Objetivos en Inicio",
                 "Objetivo vencido: Practicar dibujo técnico", "Consultar Objetivos en Inicio",
                 "Cobertura parcial · 1 de 6 fuentes vigentes", id="P0H-T03"),
    pytest.param("finance", "Finanzas", "Consultar cuenta demo ARS",
                 "Saldo al corte: ARS 50,00", "Elegí una cuenta para consultar.", None, id="P0F-R04"),
])
def test_real_split_revokes_read(key, section, query, disclosure, passive, extra):
    exercise(key, section, query, disclosure, passive, extra)
