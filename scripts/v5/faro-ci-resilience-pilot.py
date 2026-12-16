#!/usr/bin/env python3
"""Isolated DEV pilot: conservative recovery and exact binary evidence."""
import hashlib
import json
import os
from pathlib import Path
import random
import re
import shutil
import struct
import subprocess
import sys
import time
from xml.etree import ElementTree as ET

ROOT = Path("ci-pilot-evidence")
VARIANT = "productFirstDev"
ROLES = ("app.apk", "test.apk", "fixture.zip", "fixture.properties")
FLAGS = ("--no-daemon", "--max-workers=1", "--no-parallel",
         "--no-configuration-cache", "--no-build-cache", "--console=plain",
         "-Pkotlin.compiler.execution.strategy=in-process",
         "-Dorg.gradle.jvmargs=-Xmx4096m -XX:MaxMetaspaceSize=1024m -Dfile.encoding=UTF-8")
TASK = re.compile(r"^> Task (\S+)(?: (.+))?$")
BUILD_TASK = re.compile(r"(compile|kapt|ksp|dex|package|assemble|merge.*resources)", re.I)
SAFE_STATUS = {"UP-TO-DATE", "NO-SOURCE", "SKIPPED"}


def require(ok, reason):
    if not ok:
        raise ValueError(reason)


def digest(path):
    path = Path(path)
    require(path.is_file() and not path.is_symlink() and path.stat().st_size > 0,
            "missing, empty or nonregular file: " + str(path))
    h = hashlib.sha256()
    with path.open("rb") as f:
        for block in iter(lambda: f.read(1024 * 1024), b""):
            h.update(block)
    return h.hexdigest()


def tasks(log):
    return [m.groups() for line in log.splitlines() if (m := TASK.fullmatch(line.strip()))]


def classify(log, mode):
    require(mode in ("offline", "online"), "unknown mode")
    if re.search(r"(?im)(^e: |\bAssertionError\b|Compilation error|There were failing tests|"
                 r"FARO_PROTOCOL_(?:GATE|PREFLIGHT)_STOP|hash mismatch|checksum mismatch|"
                 r"INSTRUMENTATION_(?:RESULT|STATUS)|Tests on .* failed|Permission denied|"
                 r"Could not install|FATAL EXCEPTION)", log):
        return "stop"
    if any(status not in SAFE_STATUS and BUILD_TASK.search(name)
           for name, status in tasks(log)):
        return "stop"
    if not re.search(r"Could not (?:resolve|determine the dependencies|GET|HEAD|download)", log):
        return "stop"
    if mode == "offline":
        return "cache-miss" if re.search(
            r"No cached (?:version|resource)|not available for offline mode", log) else "stop"
    if not re.search(r"https://(?:repo\.maven\.apache\.org|dl\.google\.com|maven\.google\.com|"
                     r"plugins\.gradle\.org)/", log):
        return "stop"
    if re.search(r"Received status code 429(?:\D|$)", log):
        return "429"
    if re.search(r"Read timed out|Connect timed out|Connection reset|Connection prematurely closed", log):
        return "transport"
    return "stop"


def retry_delay(log, category, attempt, remaining, jitter=0):
    if category not in {"cache-miss", "429", "transport"} or attempt >= 3:
        return None
    if category == "cache-miss":
        return 0
    delay = (30 if attempt == 1 else 90) + jitter
    if re.search(r"retry-after", log, re.I):
        match = re.search(r"(?im)\bRetry-After\s*:\s*(\d+)\s*$", log)
        if not match:
            return None
        delay = max(delay, int(match.group(1)))
    return delay if delay <= remaining else None


def initial_mode(cache):
    require(cache in ("hit", "miss"), "unknown cache provenance")
    return "offline" if cache == "hit" else "online"


def run_build(cache, stage, args):
    require(stage in {"fixture", "apk", "utp"}, "stage not approved")
    mode, remaining = initial_mode(cache), 180
    ROOT.mkdir(exist_ok=True)
    for attempt in range(1, 4):
        logpath = ROOT / f"{stage}-attempt-{attempt}.log"
        command = ["./gradlew", *FLAGS, *(["--offline"] if mode == "offline" else []), *args]
        with logpath.open("x") as out:
            try:
                rc = subprocess.run(command, cwd="v5", stdout=out, stderr=subprocess.STDOUT,
                                    timeout=1800, check=False).returncode
            except subprocess.TimeoutExpired:
                rc = 124
        log = logpath.read_text(errors="replace")
        print(log, end="")
        category = "pass" if rc == 0 else ("stop" if rc == 124 else classify(log, mode))
        wait = retry_delay(log, category, attempt, remaining, random.randint(0, 10))
        with (ROOT / "build-attempts.jsonl").open("a") as record:
            record.write(json.dumps(dict(stage=stage, attempt=attempt, mode=mode, rc=rc,
                                         classification=category, next_wait_seconds=wait)) + "\n")
        if rc == 0:
            shutil.copyfile(logpath, ROOT / f"{stage}-success.log")
            return
        require(wait is not None, f"{stage}: STOP ({category}, exit={rc})")
        remaining -= wait
        if category == "cache-miss":
            mode = "online"
        time.sleep(wait)
    raise ValueError("retry budget exhausted")


def cache_status(matched, prefix):
    require(bool(prefix) and prefix.endswith("-"), "invalid cache prefix")
    if not matched:
        return "miss"
    require(re.fullmatch(re.escape(prefix) + r"[0-9]+-[0-9]+", matched) is not None,
            "incompatible cache provenance")
    return "hit"


def environment():
    return {
        "os": os.environ["RUNNER_OS"], "arch": os.environ["RUNNER_ARCH"],
        "java": subprocess.check_output(["java", "-version"], stderr=subprocess.STDOUT,
                                        text=True).strip(),
        "wrapper_sha256": digest("v5/gradle/wrapper/gradle-wrapper.properties"),
        "cache_provenance_sha256": digest(ROOT / "cache-provenance.txt"),
    }


def live_files():
    tests = sorted(Path("v5/app/build/outputs/apk/androidTest/productFirstDev").rglob("*.apk"))
    require(len(tests) == 1, "expected one test APK")
    assets = Path("v5/app/src/productFirstDev/assets")
    return dict(zip(ROLES, (
        Path("v5/app/build/outputs/apk/productFirstDev/app-productFirstDev.apk"),
        tests[0], assets / "faro-product-finance-enrollment.zip",
        assets / "faro-product-finance-enrollment.properties")))


def metadata(path):
    return {"sha256": digest(path), "size": Path(path).stat().st_size}


def seal(bundle, files, source, env):
    require(re.fullmatch(r"[0-9a-f]{40}", source) is not None, "invalid source")
    require(set(files) == set(ROLES), "wrong binary roles")
    bundle.mkdir(parents=True, exist_ok=False)
    records = {}
    for name in ROLES:
        records[name] = metadata(files[name])
        shutil.copyfile(files[name], bundle / name)
        require(metadata(bundle / name) == records[name], "copy changed")
        (bundle / name).chmod(0o444)
    manifest = dict(schema=1, source_sha=source, variant=VARIANT, environment=env, files=records)
    path = bundle / "manifest.json"
    path.write_text(json.dumps(manifest, indent=2, sort_keys=True) + "\n")
    path.chmod(0o444)
    return digest(path)


def verify_bundle(bundle, files, source, env, expected_manifest):
    path = bundle / "manifest.json"
    require(digest(path) == expected_manifest, "manifest hash mismatch")
    manifest = json.loads(path.read_text())
    require(set(manifest) == {"schema", "source_sha", "variant", "environment", "files"}
            and manifest["schema"] == 1 and manifest["source_sha"] == source
            and manifest["variant"] == VARIANT and manifest["environment"] == env,
            "manifest identity mismatch")
    require(set(files) == set(ROLES) == set(manifest["files"]), "wrong binary roles")
    require({p.name for p in bundle.iterdir()} == set(ROLES) | {"manifest.json"},
            "unexpected bundle entries")
    for name in ROLES:
        require(metadata(bundle / name) == manifest["files"][name] == metadata(files[name]),
                "binary hash/size mismatch: " + name)


def verify_live():
    verify_bundle(ROOT / "binaries", live_files(), os.environ["GITHUB_SHA"],
                  environment(), (ROOT / "manifest.sha256").read_text().strip())


def verify_tasks(log):
    seen = tasks(log)
    require(bool(seen), "no Gradle task evidence")
    active = [(name, status) for name, status in seen if status not in SAFE_STATUS]
    require(active.count((":app:connectedProductFirstDevAndroidTest", None)) == 1,
            "instrumentation task not executed exactly once")
    require(all(status is None and name in {":verifySpecBaselineFresh",
                ":app:connectedProductFirstDevAndroidTest"} for name, status in active),
            "unexpected active/rebuilt task: " + repr(active))
    require("BUILD SUCCESSFUL" in log and not re.search(
        r"(?im)^\s*Downloading\b|Could not resolve|Received status code 429", log),
        "build failure or unexpected resolution")


def verify_results(root):
    originals = []
    for font in ("1.0", "2.0"):
        e = root / f"font-{font}"
        xml = e / "style-original.xml"
        cases = list(ET.parse(xml).iter("testcase"))
        require(len(cases) == 2 and {c.get("name", "")[:3] for c in cases} == {"s01", "s02"}
                and all((c.get("classname") or "").endswith(
                    "S4FinanceD25HomeStyleAlignmentAndroidTest") for c in cases)
                and all(c.find(k) is None for c in cases for k in ("failure", "error", "skipped")),
                "missing or failing original XML cases")
        originals.append(xml)
        for label, expected in (("api.txt", "35"), ("font-scale.txt", font),
                                ("airplane.txt", "1"), ("wifi.txt", "0")):
            require((e / label).read_text().strip() == expected, label + " mismatch")
        require("1080x2340" in (e / "viewport.txt").read_text()
                and "480" in (e / "density.txt").read_text(), "viewport mismatch")
        require(not (e / "emulator-crash.txt").read_text().strip(), "emulator crash")
        verify_tasks((e / "style-original.xml.log").read_text())
        for theme in ("dark", "light"):
            for state in ("home", "attention", "empty", "ars", "action-ars", "usd", "action-usd"):
                png = e / f"style-style-{state}-{theme}.png"
                data = png.read_bytes()
                require(len(data) > 1024 and data[:8] == b"\x89PNG\r\n\x1a\n"
                        and struct.unpack(">II", data[16:24]) == (1080, 2340), "invalid PNG")
                originals.append(png)
    require((root / "source-sha.txt").read_text().strip() == os.environ["GITHUB_SHA"],
            "source SHA mismatch")
    (root / "original-sha256.txt").write_text("".join(f"{digest(f)}  {f}\n" for f in originals))
    print("PILOT_ORIGINALS_PASS 4 tests, 28 PNG, two offline task logs")


def main():
    command, *args = sys.argv[1:]
    if command == "build":
        require(len(args) >= 3, "build requires cache status, stage and tasks")
        run_build(args[0], args[1], args[2:])
    elif command == "cache":
        print(cache_status(*args))
    elif command == "seal":
        value = seal(ROOT / "binaries", live_files(), os.environ["GITHUB_SHA"], environment())
        (ROOT / "manifest.sha256").write_text(value + "\n")
        verify_live()
    elif command == "verify":
        verify_live()
    elif command == "tasks":
        verify_tasks(Path(args[0]).read_text())
    elif command == "results":
        verify_live()
        verify_results(ROOT)
    else:
        raise ValueError("unknown command")


if __name__ == "__main__":
    try:
        main()
    except (ValueError, OSError, KeyError, subprocess.SubprocessError) as exc:
        print("FARO_CI_PILOT_STOP:", exc, file=sys.stderr)
        sys.exit(1)
