# Asuntos M5 · RED_FIX2: diagnóstico de SnapshotStateObserver, exact2

## B1
CI 51672605586 source ea37b038bec38ecbee2ea9891abff3dc30cdf867, guard 51672605596 SUCCESS, wait 601842893c1d0caf6b596fa05f33857a25e943ca guard 51672664348 SUCCESS. Build 159728405251 SUCCESS; integrated 159733837703 FAIL in M01 (8.077s), M02 NOT_RUN. S3 Home notice 51672605613 SUCCESS. Red ZIP 17804228961 91ec02e646d7d085b4ee07f683c894a3f1c916c9a8c9ecc3196945f3935e7f33 XML 402cfd8914d4ed9126a425294c20c2bac064ae4bb5305c140aca392025565c09 one fail. Producer 17803667292 e08d3264698076a6ea22ff2b5a84991dccc62958347608441916f2597ea369f0, build 17804495465 242e6d8e628927ff361d01a713162d45babca52ec53962d103a823ed2f87d6ae. ZIP hashes and CRC, manifest and actual APK hash verified. apk 9f028fd18104685f48084934b25d3332f0f10ad8c031444bbd3c40e47c1c6d82 test d5747f6ee651f46ec3904c0ea13a7428970b309e19f428c7cdcbee3f1ebb1ee9.
## B2
Different failure than first Home text selector: IllegalArgumentException Detected multithreaded access to SnapshotStateObserver previousThreadId=50 currentThread=main, draw path under Espresso. No FARO application frame, post-crash buffer empty, no mutation log or m01-chat PNG. Cannot localize first failing gesture from original. Previously documented equivalent runtime signature in FARO_PRODUCT_PHASE2_P002B_OBSERVER_WAIT_RED_FIX_20261209.md, subsequently passed with explicit settling and non-racing observation. No evidence to attribute unequivocally to app or test. No retry indiscriminately. Local SDK absent.
## B3
AndroidX source https://android.googlesource.com/platform/frameworks/support/+/refs/heads/androidx-concurrent-release/compose/runtime/runtime/src/commonMain/kotlin/androidx/compose/runtime/snapshots/SnapshotStateObserver.kt requires same-thread layout/draw; https://issuetracker.google.com/issues/295745057 describes concurrent draw symptoms including UI tests. Inference: asynchronous traversal during test semantics/touch may expose the race, not a proven root cause. Direct exact Compose accessibility click is the real exposed action with same destination; retain check of foreground and visible semantics, settle main frame before subsequent interrogation, add phase markers to original log. Do not suppress runtime exceptions or adjust product/dependencies.
## B4
Same exact2 human authorization: 
- v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4MatterM5IntegratedAndroidTest.kt
- .github/workflows/faro-v5-product-first-asuntos-m5-integrated-android.yml
## B5
One directed diagnostic/fix attempt integrated 100 only, same exact read/Review/Apply/receipt/cold restart oracles; wait real frames with bounded latch before and after specific gestures, record stage start/completion (no test success simulation). Prior 2 focus originals unaffected; preserve method and helper bytes used by focus. If same runtime signature repeats, STOP and localize, no blind repeat. No production or G15.
## B7
RED_FIX2, 2 original PASS, M01 FAIL, M02 NOT_RUN. M6 OPEN. Same scope human exact2.
