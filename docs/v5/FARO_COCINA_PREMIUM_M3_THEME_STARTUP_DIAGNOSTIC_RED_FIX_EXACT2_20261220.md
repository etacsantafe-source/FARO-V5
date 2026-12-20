# Cocina M3 RED_FIX exact2 — startup barrier and failure diagnostics
20/12/2026. S4_PRODUCT_FIRST_COCINA_PREMIUM_M3_DEV, original user-authorized exact7 subset, base 845fec4467c27fbd5f6c1cf7b9910f92b761341d guard 50663136943 SUCCESS, writer RELEASED 4397. Test/CI only; no application changes.
## B7
RED_FIX not PASS for 603478cdd9ca749dbaef871f29f2313e03487821, guard 50663131565 SUCCESS, directed surface 50663131508, Home 50663131543, V2 core 50663131518 all SUCCESS. CI 50663131520 job 156330179572 FAILURE; original ZIP artifact 17381288717 verified SHA256 6160a938bd33a9fe7c41a66855120a1189706cd3f49355d8fb3f74a19e6370c2. D14 7/7, Cocina 100% 1/3 k03 empty/legacy PASS, k01 and k02 FAIL waiting navigation before entering Cocina (lines 160/142). No valid Cocina PNG, 200% NOT_RUN. No evidence of external ANR or crash; do not assume infrastructure or retry unchanged SHA. Inventory typography delta not visually verified.
## B1
Both failures occur before Cocina opens, in themes first-stage shell readiness. ProductFirstDevActivity opens private Workspace asynchronously on onResume; onPause closes current session, increments generation, replaces native content; onDestroy shuts down executor but pending opening may still finish. themes() issues first night-mode command immediately after launch and before initial actual shell readiness. Plausible startup/recreation overlap, not proven: available logs do not expose native status, focus or stage. Previous fixture-only barrier addressed override but not initial recreation. No unsupported claim of definitive root cause.
## B2
Await real shell before first theme switch and after each configuration change before executing existing journey or fixture install. Preserve actual Android theme transition, both themes, actual host unknown, explicit preview, empty and legacy isolation. No app/owner modifications, retries, sleeps or increased timeout. Diagnostic failure reports stage, current native text, lifecycle, focus and uiMode, original screenshot before cleanup; workflow collects those optional extras, window/logcat on failure and retains original tests/capture oracles.
## B3
Reuse authored navigation semantics and real ProductFirst startup admission; not a new host or fake data. No relaxation of test conditions. Distinguish session failure/foreground external dialog from actual UI if still red through direct original evidence.
## B4
Literal routes:
1. `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4KitchenM3ProductAndroidTest.kt`
2. `.github/workflows/faro-v5-product-first-ux-d14-global-navigation-android.yml`
Existing workflow fixtureExact branch already admits these two literal routes with same-unit RED_FIX; maintain all lanes, original exact diff, gate/SDK/Android isolation, 7 D14 + 6 Cocina and 20 required PNG. Optional diagnostics not counted as acceptance captures.
## B5
STOP if any test fails; classify from new diagnostic, no speculative retries. Existing product code remains unchanged including Inventory typography; Finance/Home frozen. No M4, G15, production, permissions or data changes. D0 then separate READY after guard, exact2 B6, WAIT_CI writer RELEASED.