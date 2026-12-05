# W09 E3C2B — correct module boundary, not an Android dependency expansion

## B1
Same failed directed run 47515659405 at ff2a4cffda98b1b05e6a9151f3bc8a15bb284911: unresolved Foundation import in the app source set. The exact1 removal in the prior RED_FIX note was not implemented or made READY. Inspection of the build reveals the root cause: only :surface applies the Compose compiler plugin and owns Compose UI/Foundation; :app does not apply it. An app @Composable declaration or composable function signature would be another cross-module build defect even if one import were removed.

## B2
Reuse the existing :surface AndroidView/View factory wiring (e.g. Objective and Matter UI) and module dependency direction. Use no new dependencies or compiler plugins. V4.4 and all owner ports/tickets/selections remain untouched.

## B3
Define a plain Android controller interface in :surface; the activity supplies a factory returning the already-scoped native controls and read port. :surface alone wraps the View in Compose, tracks active composition and calls controller revoke/close on detach or pause. The native controller owns a bounded main coroutine scope, canceled on close, and still submits prepared technical reads only off main. Reject moving Compose into :app or widening any reader permissions to bypass the architectural break.

## B4
Exact4 candidates:
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W09Sql16SyntheticRadar.kt
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevActivity.kt
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5RadarPanels.kt
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5SurfaceHost.kt
Same directed workflow, no new test selection, same expected original API35 evidence.

## B5
The delta is presentation wiring and lifecycle control, keeping the pause/close and per-selection checks, no new storage/read/write authority. First verify this audit guard and separate exact4 READY; require prior RED_FIX evidence, exact preflight, writer and source run. No B7 PASS without originals.

## B7
RED_FIX continues; first source-set issue did not run Android tests. Completed previous guard 47516187195 SUCCESS. No functional commit between the failed SHA and this differential audit.
