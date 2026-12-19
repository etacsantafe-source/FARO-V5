# FARO D25 Premium — ARGB Kotlin RED_FIX exact2 NO READY
## B7 — RED_FIX
Code 4050301fbe3e5cb30b515589142478a0cc1cf444; CI 50528469078 FAILURE job 155909361302, step Build ProductFirst app and Android test APKs. Original job log Kotlin ARGUMENT_TYPE_MISMATCH: actual Long, expected Int, FaroV5ProductFinanceD25Presentation.kt:714. Preflight and pilot tests SUCCESS; Android instrumentation NOT_RUN, no new PNG. Artifact identified 17325834382 digest sha256:040c0b268cea6b86dc2703f23e651dd2466bca7a64bde295c74a849fc9c704b0, not downloaded or independently hashed in this turn. Code guard 50528468932 SUCCESS, checkpoint guard 50528475622 SUCCESS. No infrastructure retry.
## B1
HEAD 6e091b0432edf20e17938820e1267af53096139c; code guard and log verified. Prior certified 70 tests and 64 PNG historical only.
## B2
Introduced mask 0x80000000 exceeds signed Int max, inferred Long for bitwise Int.or. Exact line checked against source.
## B3
Use 0x80000000.toInt() (same ARGB lower 32 bits; no change to shader palette or intended alpha). Alternative negative decimal less legible; no library/engine change.
## B4
Same unit S4_PRODUCT_FIRST_FINANCE_D25_DASHBOARD_DEV; within user's already authorized exact4, narrow exact2: 
- v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFinanceD25Presentation.kt
- .github/workflows/faro-v5-finance-d25-dashboard-android.yml
Workflow add exact RED_FIX predecessor branch for 4050301fbe3e5cb30b515589142478a0cc1cf444 and same paths; retain all existing cases and matrix.
## B5
Prove mask stays 0x80 alpha, verify jq positive and negatives, YAML, exact diff. CI 32 JVM/38 Android/64 PNG minimum; no bypass, no Home or financial logic alteration, no tests removed. Local SDK/compiler unavailable. STOP if guard or CI fails; original CI evidence retained. No new code in D0. READY separate after guard.
