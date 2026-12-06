"""W11 real split-screen probe. Only the pinned APK on a disposable API35 emulator."""
import re
import time

import pytest

from scripts.v5.test_w11_a3_exact_artifact_ui_restart import (
    APP, EVIDENCE, FLOWS, exact_installation,
)

SETTINGS = "com.android.settings"
TOP = re.compile(r"topResumedActivity\s*[:=].*?\s([A-Za-z0-9._]+)/[^\s}]+.*?\bt(\d+)\b")


def state(d, name):
    result = d.shell("dumpsys", "activity", "activities")
    (EVIDENCE / (name + ".txt")).write_text(result)
    match = TOP.search(result)
    return result, (match[1], int(match[2])) if match else None


def wait_top(d, expected, name):
    for _ in range(12):
        dump, result = state(d, name)
        if result is not None and result[0] == expected:
            return result[1]
        time.sleep(0.5)
    raise AssertionError(f"top-resumed activity did not become {expected}")


def exact_visible_split(dump, tasks):
    for task in tasks:
        lines = [line for line in dump.splitlines()
                 if re.search(r"\bTask\{[^}]*?#" + str(task) + r"\b", line)]
        if not any(("mode=multi-window" in line or "windowingMode=multi-window" in line)
                   and "visible=true" in line
                   for line in lines):
            return False
    return True


def test_real_split_screen_revokes_consent_on_effective_focus_loss(exact_installation):
    d, _, _, _ = exact_installation
    capability = d.shell("am", "supports-split-screen-multi-window", check=False)
    (EVIDENCE / "split-capability.txt").write_text(capability)
    if capability.casefold() == "false":
        (EVIDENCE / "split-result.txt").write_text("NOT_RUN: API35 image reports no split-screen support")
        pytest.skip("API35 image reports no split-screen support")
    app_task = wait_top(d, APP, "split-before-faro")
    d.shell("am", "start", "-W", "-a", "android.settings.SETTINGS")
    settings_task = wait_top(d, SETTINGS, "split-before-settings")
    assert settings_task != app_task
    d.start()
    wait_top(d, APP, "split-before-wmshell")
    # Use the Android 15 WMShell split command, not a synthetic wm size change.
    output = d.call("shell", "dumpsys", "activity", "service", "SystemUIService",
                    "WMShell", "splitscreen", "moveToSideStage", str(settings_task), "1", check=False)
    (EVIDENCE / "split-command.txt").write_bytes(output.stdout + output.stderr)
    for _ in range(16):
        dump, _ = state(d, "split-system-tasks")
        if exact_visible_split(dump, (app_task, settings_task)):
            break
        time.sleep(0.5)
    else:
        (EVIDENCE / "split-result.txt").write_text(
            "NOT_RUN: approved-shell split request did not yield two provably visible multi-window tasks")
        pytest.skip("Could not automate and independently prove real split on this API35 image")

    # Settings is side stage 1, below FARO in the portrait emulator.
    # The outer margin deliberately avoids changing a preference or activating a FARO control.
    edge = str(d.width // 40)
    faro_y, settings_y = str(d.height // 4), str(d.height * 3 // 4)
    d.shell("input", "tap", edge, faro_y)
    assert wait_top(d, APP, "split-faro-focused") == app_task
    if d.find(d.dump(), "Abrir Chat local de desarrollo", interact=True) is not None:
        d.open_chat()
    owner = FLOWS[1]
    d.section(owner.section)
    d.tap(owner.grant_read)
    d.wait(owner.read, interact=True, scroll=True)
    d.dump("split-granted-before-focus-loss")
    pid = d.pid()
    d.shell("input", "tap", edge, settings_y)
    assert wait_top(d, SETTINGS, "split-settings-focused") == settings_task
    away, _ = state(d, "split-faro-visible-unfocused")
    assert exact_visible_split(away, (app_task, settings_task))
    assert d.pid() == pid
    d.shell("input", "tap", edge, faro_y)
    assert wait_top(d, APP, "split-faro-refocused") == app_task
    assert d.pid() == pid
    resumed = d.dump("split-faro-return-ui")
    assert d.find(resumed, owner.read, interact=True) is None, "read grant survived actual split focus loss"
    assert d.find(resumed, owner.receipt, prefix=True) is None
    d.wait(owner.grant_read, interact=True, scroll=True)
    result = d.call("shell", "dumpsys", "activity", "service", "SystemUIService",
                    "WMShell", "splitscreen", "exitSplitScreen", str(app_task), check=False)
    (EVIDENCE / "split-exit-command.txt").write_bytes(result.stdout + result.stderr)
    for _ in range(14):
        full, focus = state(d, "split-return-fullscreen")
        if focus and focus[0] == APP and not exact_visible_split(full, (app_task, settings_task)):
            break
        time.sleep(0.5)
    else:
        raise AssertionError("real split mode did not return to FARO fullscreen")
    d.verify_installed()
    (EVIDENCE / "split-result.txt").write_text("PASS: two real split tasks, focus round trip, same PID, grant revoked")
