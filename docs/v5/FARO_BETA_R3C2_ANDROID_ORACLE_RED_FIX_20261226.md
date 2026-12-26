# FARO R3-C2 RED_FIX — Android SQLite oracle and platform hardlink denial

## B7
Source 23dad34511e899c6a328c120a0161c22b6384667, guard 51992522123 SUCCESS, WAIT 9f65836713da38e2386f2eca06bdb3406c586ac9 guard51992640157 SUCCESS. CI51992522261 FAILURE; original Linux 40/40 PASS (artifact17929801460 SHA256 44f891edbed73192043efe65df98981e499d0039d005de6f8e7feb9ee952619a), Android 28/30 PASS, 2 failed, original ZIP17930536866 SHA256 6bffb2cd81b66ac809f0ee19f2dd0e28528cd67e7f9a087b7e0cac87c66969f5; XML dc340da588cfd74e1c291ec0bfed88e8739389b629598463c708e7f798d230a2. D07 actual valid WAL-only row accepted and WAL-only schema rejected before hardlink creation failed at test line232 AccessDeniedException (Android filesystem security). D03 actual after-phase reopen denied at BetaGenesisSeal.captureHistorical line153 exact stage namespace, native mutation oracle did not force WAL; unknown extra name not logged, cannot assert specific name. No B7 PASS. Automatic S3 receipt, G4, Home, M1M2 SUCCESS metadata.

## B1
Preserve originals and 28 passing Android cases, Linux40. Need D03/D07 correction plus D09 impacted synthetic mutation helper. Source production files unchanged.

## B2
Use native Android explicit ENABLE_WRITE_AHEAD_LOGGING, confirm PRAGMA journal_mode WAL, actual row and checkpoint, diagnostic exact stage names after verified close, no product deletion or relaxing allowed namespace. If native oracle still leaves illegal residue, STOP on same cause. D07 if actual hardlink created, verify material denial; if Android AccessDeniedException, assert no alias was created and record OS rejection, not claim application-level hardlink test ran. Retain actual symlink, foreign/malformed WAL, unknown journal negative and original real WAL-only results. D09 assert actual schema and FK rejection stage, not false pass through earlier namespace. Test-only synthetic fixtures never product authority. C2 authenticates physical identity and schema, not arbitrary same-inode data origin or structurally compatible WAL copied by privileged same-UID actor; owner-controlled admission later.

## B3
Reuse successful WAL-only Android test, public SQLiteDatabase ENABLE_WRITE_AHEAD_LOGGING and PRAGMA; SQLite WAL docs already B3. No code security weakening, no rerun healthy 40 Linux or unaffected original 27 Android cases. New directed job exact D03/D07/D09 only; validate actual diff exactly test and workflow, original XML preserved and scope combined by unchanged production blobs.

## B4
Original approved exact8 remains; actual RED_FIX subset: v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/FaroV5BetaAndroidMaterialAdmissionApi35Test.kt and .github/workflows/faro-v5-beta-r3c2-material-admission-directed.yml. No other paths. READY separate after guard.

## B5
GO narrow test oracle only, no change to production contract or guards. New originals three exact cases PASS and original 27 (including previously passing D09 replaced with corrected evidence, so 27 retained) + Linux40, source guard and final checkpoint. Second same-cause STOP; no fake PASS. No owner grants, real data, G15, production.
