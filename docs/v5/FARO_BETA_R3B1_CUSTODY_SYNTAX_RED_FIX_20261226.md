# FARO R3-B1 — RED_FIX exact1 lexical error

## B1
Source 552849bc437860a85b4874e768df5157e9dbd341, CI 51891491031 FAILURE, job 160433731671 original log :maintenance:compileKotlin FAILED Kotlin SYNTAX Expecting an element, Sql16DevPointerRoot.kt:50. No original XML produced; zero tests run, NOT_RUN. Code guard 51891491006 SUCCESS and wait checkpoint ce09c4d568c203e35fa409b66c025c47f410b2d1 guard 51891586154 SUCCESS. Static review in WAIT_CI identified the literal backslash-n between Boolean OR operands.

## B2
One lexical error: replace literal backslash-n with actual newline. Keep both BetaGenesisNamespace.deniesLegacy(root) and every prior P2 denial operand logically identical. No new routes, no logic changes.

## B3
Preserve original CI log and explicit not-run; no CI infrastructure changes. Recompile and run all B1+A directed tests.

## B4
Actual functional delta exactly one path: v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevPointerRoot.kt. Original approved exact6 READY kept solely to meet unchanged workflow parent scope length invariant; no scope expansion.

## B5
Verify diff exactly one line split, no weakening and preflight; original CI red preserved, require all twenty named original XML cases with zero failures/errors/skips. Additional failures require actual evidence, STOP after repeated cause.

## B7 RED_FIX
Syntax error prevents all tests. B1 not PASS; RED_FIX in same authorized unit. No beta, pointer or grant.
