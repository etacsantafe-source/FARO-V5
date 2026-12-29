# FARO A1 — native test RED_FIX exact2, NO READY
Base 3c0cc3720cf652625ac1be1f7bd01c1a6d93c576, guard52432153998 SUCCESS, writer RELEASED5710 (CAS stale read recovered without publication), permission BLOCKED. Unit S4_PRIVATE_ALPHA_A1_VISUAL_ONLY, human exact11 Sentinel_d7f54943a6048191b384d6fb3c421ea4.
## B7 — RED_FIX e5e69ca46b5ae794263441d3a7cedc434d5f1c5a
Run52432016041 job162193648622: build, lintVitalPrivateAlpha, manifest and install PASS; native test red. Original ZIP18107866608 SHA256 0972fab8c549ef3a30560e394b552f0e0063c3d2ffcae12a91636814cd11d08b CRC/digest verified. XML SHA256 1ad473bd40bb43c972be412ca117646931dd62f67a36abb9d9ac4c1687a73caf 4 tests, 1 PASS, 3 failures, zero errors/skips. APK pair18106234216 digest ee5974c5215886da868dc7b9e0e2c2dcc2010b4d2e25ce32066bd525d5d5e1b9 verified original inner and before/after device proofs: app 1006cd82482392e362f68114ffba2d7eab8317b208766d5e92d4955dac7d0d67 test 842cd1c08ac697622dd33e5a4d2d322060ef0396d28ff1abf7a923f3a2b988bf. v01CleanPrivateHostAndManifest PASS 1.563s retain. v02 capture NumberFormatException wc output file/total despite valid PNG. v03/v04 performScrollTo on visible fixed Ajustes footer outside scroll column. Prior donor 5/5 unaffected; guard52432016196 SUCCESS. No B7 global PASS.
## B1
Original evidence above. Source drawer verifies fixed Ajustes footer external to scrolling column. D25 native tags and Button actions inspected. Lint red resolved.
## B2
Correct screenshot size via stat -c %s (same >10000 assertion) and Compose scroll only when target not displayed, preserving visibility assertion/click/idle/title. No app change.
## B3
ADAPT existing helpers. No suppressions, sleeps, changed product or reduced tests. Rerun only v02 v03 v04, retaining v01 and donor original lineage; use actual Android Actions.
## B4 — exact2
- v5/app/src/privateAlphaAndroidTest/kotlin/ar/com/faro/v5/app/FaroV5PrivateAlphaApi35Test.kt
- .github/workflows/faro-v5-private-alpha-a1-visual-directed.yml
Original exact11 subset. Workflow exact2 preflight and prior red SHA, selectors three failed, verifier 3 exact; retains all build/lint, manifest/device APK proofs, eight screenshots and restart. Local YAML/Bash/embedded Python parse PASS; test SHA256 8096f1f3d592b49908dfdee202602580091d41fb81ef8d9a6583cd1ec1a1b614 workflow aa90c541ad72072dfb850b1dc8a1963359566531dccc49f6054879147c52166b.
## B5
No owner/production/G15/Auto/Noche/new scope/signing. Test-only differential; certify original v01 after exact compare, three corrected originals and guard. No distro; A2 later. Separate READY after documentary guard.
