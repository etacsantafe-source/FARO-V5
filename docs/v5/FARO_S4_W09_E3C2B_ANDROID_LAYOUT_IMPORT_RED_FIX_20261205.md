# W09 E3C2B — compile delta: AndroidView modifier

## B1
Code ff2a4cffda98b1b05e6a9151f3bc8a15bb284911; gate 47515659397 SUCCESS. CI 47515659405 failed before Android tests in job 145660512271: `:app:compileV2CoreDevKotlin` reports `UNRESOLVED_IMPORT` on `androidx.compose.foundation.layout.fillMaxWidth` in this app source set. No original XML; emulated acceptance NOT_RUN.

## B2
No V4.4 or owner behavior affected. Keep AndroidView already provided by Compose UI, and leave the independently scoped buttons and read logic intact.

## B3
Remove the optional Foundation modifier/import instead of exporting or adding a new UI dependency or broadening host APIs. AndroidView's default modifier suffices for the stacked native controls; verify on API35 font200.

## B4
Exact one candidate: v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W09Sql16SyntheticRadar.kt. Re-run the same directed workflow, requiring original XML and target/test APK asset boundaries. No runtime permission change.

## B5
Local import shape/preflight and separate SUCCESS guard/READY exact1 before any code. No weakened auth, no rollback of A, no W09 global or downstream claim.

## B7
RED_FIX for ff2a4cffda98b1b05e6a9151f3bc8a15bb284911; intrinsic source-set compilation issue only as identified above. Preserve code guard, A B7 and release writer before CI.
