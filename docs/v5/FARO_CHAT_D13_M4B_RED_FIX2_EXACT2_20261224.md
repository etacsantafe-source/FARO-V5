# Chat D13 M4B RED_FIX2 exact2 (DEV)

## B1
Base 4095f7acc228d351908c1208730c6945b877cb8e and RED_FIX B6 d463f9f6050db5ad58e7a7e4394d439c6d4e629a; guards 51518054600 and 51518077302 SUCCESS. Existing M4B exact4 human authorization covers these same two routes. No changes to app functionality, Finance, other owners, permissions or G15.

## B2
CI 51518054568 build SUCCESS, B01 1/1 FAIL at line 145 after successful Finance destination. Original ZIP 17740418099 SHA256 d5f69a2220150f0450b5c8309695879996c607310af2fd2a2a817b10d246c659 CRC and XML verified. Finance status IDLE, no approval; different failure from previous Chat→Finance route (now verified). Root cause definite: Finance D25 has separate home/movements/load pages; p004d2-open exists on hidden load page; old harness only checked enabled, not isShown. The real control fail-closes when hidden. Scope marker is now present. Producer ZIP 17739648791 SHA256 a0513b429c52b3589daac8def40c55dbd18b8b95f8e9abdd7c86c551b86b8b9b verified all seals and both actual APKs. App ZIP content compared to prior producer: DEX, manifest, resources, native lib identical, only four generated enrollment asset entries differ; operation/purpose/sequence/target and seeded Reality DB identical. B02 original remains 1/1 XML PASS; no CI success claim.

## B3
Use real visible D25 Cargar movimiento button (only shown candidate, no hidden button actions); assert d25-load-detail visible and enabled real review controls. After scroll require global visible rectangle and foreground. Re-enter load page on each Finance visit. Preserve B01 all authentic receipt/identity/ledger assertions. B02 test body and helpers unchanged; no repeat.

## B4
- v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4ChatD13M4BContextualExpenseReviewAndroidTest.kt
- .github/workflows/faro-v5-product-first-chat-d13-m4b-contextual-expense-review-android.yml

## B5
GO only exact2 following guard/READY, scope B01 100%. Do not broaden authority or relax checks. Unmodified app and original B02 evidence, confirm new producer and B01 originals. Stop repeated same cause if it recurs.

## B7
RED_FIX, not PASS. Real destination now achieved, hidden control rejected; keep original red evidence.
