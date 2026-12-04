#!/usr/bin/env python3
"""Verify the original GitHub Actions evidence for all 20 W06 cases, without rerunning certified cases."""
import argparse
import hashlib
import io
import json
import re
import subprocess
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path

REPO = "etacsantafe-source/FARO-V5"
IDS = [f"T{i:02}" for i in range(1, 21)]
MAX_ZIP = 20_000_000
MAX_XML = 4_000_000


def check(predicate, reason):
    if not predicate:
        raise SystemExit(reason)


def gh(path):
    return subprocess.check_output(["gh", "api", f"/repos/{REPO}/{path}"], timeout=30)


def sha(data):
    return hashlib.sha256(data).hexdigest()


def evidence(source, head):
    code = source["code"]
    check(re.fullmatch(r"[a-f0-9]{40}", code), "invalid evidence code SHA")
    ids = (source["ci"], source["guard"], source["artifact"])
    check(all(type(i) is int and i > 0 for i in ids), "invalid evidence IDs")
    ci, guard, artifact_id = ids
    check(subprocess.run(["git", "merge-base", "--is-ancestor", code, head]).returncode == 0,
          "evidence code is not an ancestor of this checkpoint")
    for run_id in (ci, guard):
        run = json.loads(gh(f"actions/runs/{run_id}"))
        check(run["head_sha"] == code and run["conclusion"] == "success", "exact-run SHA or verdict mismatch")
    artifact = json.loads(gh(f"actions/artifacts/{artifact_id}"))
    check(artifact["workflow_run"]["id"] == ci and artifact["workflow_run"]["head_sha"] == code and
          not artifact["expired"] and 0 < artifact["size_in_bytes"] < MAX_ZIP, "unbound or expired artifact")
    zip_data = gh(f"actions/artifacts/{artifact_id}/zip")
    check(len(zip_data) < MAX_ZIP and "sha256:" + sha(zip_data) == artifact["digest"] == "sha256:" + source["zip"],
          "original ZIP differs from artifact or recorded digest")
    reports = {r["xml"]: set(r["cases"]) for r in source["reports"]}
    seen = {}
    all_cases = set()
    with zipfile.ZipFile(io.BytesIO(zip_data)) as z:
        xml = [f for f in z.infolist() if f.filename.endswith(".xml")]
        check(0 < len(xml) <= 32, "unexpected XML file count")
        for f in xml:
            check(0 < f.file_size <= MAX_XML, "oversized original XML")
            data = z.read(f)
            md = sha(data)
            node = ET.fromstring(data)
            cases = {row.attrib["name"].split("(")[0] for row in node.findall("testcase")}
            check(node.tag == "testsuite" and int(node.attrib["tests"]) == len(cases) and
                  all(int(node.attrib[k]) == 0 for k in ("failures","errors","skipped")) and
                  not any(row.find(k) is not None for row in node.findall("testcase") for k in ("failure","error","skipped")),
                  "original case failed, skipped, duplicated or invalid")
            check(md in reports and reports[md] == cases and md not in seen, "original XML hash or cases differ")
            seen[md] = cases
            all_cases |= cases
    check(seen == reports, "unverified report")
    return all_cases


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--head", required=True)
    p.add_argument("--manifest", required=True, type=Path)
    p.add_argument("--output", required=True, type=Path)
    p.add_argument("--local-xml", required=True, type=Path)
    args = p.parse_args()
    check(subprocess.check_output(["git","rev-parse","HEAD"], text=True).strip() == args.head, "wrong checkout")
    m = json.loads(args.manifest.read_text())
    check(m["schema"] == 1 and m["state"] == "READY_FOR_FINAL_W06_VALIDATION" and set(m["remaining"]) == {"T05_LATE", "T18_ABSENT_ACCOUNT"} and
          set(m["rows"]) == set(IDS), "incomplete global matrix before verification")
    check(all(isinstance(m["rows"][i], list) and m["rows"][i] for i in IDS), "a matrix case lacks evidence")
    touched = {unit for i in IDS for unit, _ in m["rows"][i]}
    check(touched == set(m["originals"]), "missing or unreferenced evidence source")
    verified = {name: evidence(m["originals"][name], args.head) for name in sorted(touched)}
    local = ET.parse(args.local_xml).getroot()
    required_local = {
        "w06MatrixLateFinanceOwnerRevocationRollsBackBothAndReceipt",
        "w06MatrixAbsentFinanceAccountNeverPrepares",
    }
    local_cases = {case.attrib["name"].removesuffix("()") for case in local.findall("testcase")}
    check((int(local.attrib["tests"]), int(local.attrib["failures"]), int(local.attrib["errors"]),
           int(local.attrib["skipped"])) == (2, 0, 0, 0) and local_cases == required_local and
          not any(case.find(kind) is not None for case in local.findall("testcase") for kind in ("failure", "error", "skipped")),
          "the same run's two physical final cases are not clean")
    verified["same_ci_physical"] = local_cases
    m["rows"]["T05"] += [["same_ci_physical","w06MatrixLateFinanceOwnerRevocationRollsBackBothAndReceipt"]]
    m["rows"]["T18"] += [["same_ci_physical","w06MatrixAbsentFinanceAccountNeverPrepares"]]
    suite = ET.Element("testsuite", name="FARO W06 DEV evidence matrix", tests="20",
                       failures="0", errors="0", skipped="0")
    for i in IDS:
        pairs = m["rows"][i]
        check(len(pairs) == len({tuple(pair) for pair in pairs}), "duplicate evidence mapping " + i)
        check(all(test in verified[unit] for unit,test in pairs), "unproven matrix case " + i)
        ET.SubElement(suite, "testcase", classname="FaroW06Matrix", name=i)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    ET.ElementTree(suite).write(args.output, encoding="utf-8", xml_declaration=True)
    print(f"W06_EVIDENCE_PASS 20/20 original assertions, {len(verified)} scoped sources")


if __name__ == "__main__":
    main()
