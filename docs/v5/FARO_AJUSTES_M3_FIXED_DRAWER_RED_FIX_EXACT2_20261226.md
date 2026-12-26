# Ajustes M3 RED_FIX: botón fijo del drawer
## B7 RED_FIX
Source 94aba9c8bba121de75f11ca378161d5d6daac2be, guard51868122607 SUCCESS, WAIT guard51868402059 SUCCESS. CI51868122601 rojo; JVM14/14 PASS XML original SHA566044405804738eedfbd7ed7d7f569e9bc2e6cf6632bfdbd86047f24a884304 ZIP17880398828 SHA256 8e22add19c9fa404c7bc3c9f64f8787c0bf6ad4192e6d7118e43beaa77087b5a. Android 100 ZIP17880829626 SHA256 e7786e5816f536d0f25c9a03105b0d26db9e8ebe0adb7057b0133f641d27bf73 XML 63b061a5fe6d6a34507884ccfad0c7e5d397a3a0ec38fb8a8345435ad3a8b49e; 200 ZIP17881586063 SHA256 80f889b5a091c9574f20f029932fbef41c93a2fe4110165f4ebc9b3393a7b803 XML 9e9e83e46841708589a7ce60c407e9b7843832e2ae58fa9170cbc99b1eeb0108. CRC/digest verified, both t01 AssertionError no parent Scroll SemanticsAction line94 openAjustes; t02/t03 NOT_RUN. Screenshot failure-before-cleanup at 200 shows full Ajustes footer visible and fixed, separate from scrollable roots. No runtime defect demonstrated.
## B1
Correct test specifically to require fixed footer visible, click directly; not generic catch failure or bypass visibility.
## B2
No functional changes. Exact prior M3 runtime untouched; test interaction corrected. All 14 JVM +6 Android and 24 original PNG expected.
## B3
Compose scroll semantics requires scrollable ancestor; fixed drawer footer has none. Verified original visual and source.
## B4
Literal exact2 subset original approved exact4:
- v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4AjustesM3ProductAndroidTest.kt
- .github/workflows/faro-v5-product-first-ajustes-m3-android.yml
Workflow adjusts exact scope previous RED_FIX SHA; same tests/API35 themes and manifests.
## B5
GO conditional guard+READY+preflight CAS; no coverage weakening, no approval of failed runs. Certify only on original evidence. No production/Internet/install/IA activation.
