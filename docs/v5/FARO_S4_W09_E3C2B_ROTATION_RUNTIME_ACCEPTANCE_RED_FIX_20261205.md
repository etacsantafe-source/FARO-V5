# W09 E3C2B — deterministic screen selection after physical Activity recreation

## B1
Code cfb57562b01de70e129f33ba190168ecc56fa1e5 compiled including instrumentation. Guard 47516584378 SUCCESS. CI 47516584485 job 145663368281 ran one Android API35 scenario and FAILED at the last reopen: `composeClick` from line 75, waiting 40s for Chat button immediately after reopening a workspace rotated from Inicio. Original failing XML 15930844672 verified SHA-256 b60b70f501086757e0889ac1dea6178795311d13fc50a6c822e2a606695dd709. Earlier assertions for default-denied, Finance only, Need without Product denied, separate Home scopes, no expired price, and redaction on pause all ran before this failure; not a B7 PASS.

## B2
Production paths untouched. FARO's supported back stack is persisted by `rememberFaroV5ShellBackStack = rememberSaveable(...FaroV5ShellBackStackSaver)`; restored Inicio is not a read grant. A test should not presume the native launcher label targets the Chat tab after recreation.

## B3
Use real supported navigation after recreation. Require restored shell, explicitly navigate to Inicio and assert no inherited source/signal, then enter a new real Chat through the existing drawer and assert the same absent consent. Retain all earlier assertions. Do not make the app reset user choice or relax authorization/timeouts; add a clear diagnostic if shell does not open.

## B4
Exact one candidate: v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/S4W09Sql16SyntheticRadarAndroidTest.kt. Same original Android workflow, test-only correction; no change to prepare/owner/read/cutover/guard.

## B5
No evidence that the new auth grants replay on Activity rotation. Further require explicit tests on both surfaces and real session transition. If the shell itself fails to restore, keep RED_FIX and diagnose native launch state, never suppress failure. Authorize only after SUCCESS guard and separate READY exact1.

## B7
RED_FIX at cfb57562b01de70e129f33ba190168ecc56fa1e5: UI test runtime failed as above. No scope expansion, no code bypass. E3C2A remains independently PASS scoped; W09 global not done.
