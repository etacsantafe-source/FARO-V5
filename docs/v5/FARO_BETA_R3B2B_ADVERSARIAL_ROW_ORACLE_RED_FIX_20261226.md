# FARO R3-B2b — RED_FIX exact approved scope: adversarial row oracle

Base fb254e9067f533b76df5fc8851e68d075537301b, original code 7e3878c3a6e4890d924e96ab0477175c59f00fdb; guard 51961263096 SUCCESS, WAIT_CI guard 51961353957 SUCCESS. CI 51961263178 FAILURE, 39/40 original.

## B1
Artifact 17916984092 original ZIP SHA256 7de4bd016dd7bfd7798a55a45b562214437af45060406fed1f2a55202179e16e independently downloaded and parsed. TEST-ar.com.faro.v5.generation.FaroV5BetaGenesisFirstPointerTest.xml sha256 36502968f03adea729e0de921f11846f71dffe4e69c49be039aeb7273b94816b 10 tests/1 failures; TEST-ar.com.faro.v5.generation.FaroV5BetaGenesisCustodyTest.xml sha256 0d597648468b66c39aefc424f7b4a8f9c67edbaaee76c645fdb0c4dd31058057 10 tests/0 failures; TEST-ar.com.faro.v5.generation.FaroV5BetaGenesisSealTest.xml sha256 acac47f5d3292536205d0968e45d0ccc2f8edd2fe8177f63d6cc3928cd604021 10 tests/0 failures; TEST-ar.com.faro.v5.generation.FaroV5BetaCleanGenesisStageTest.xml sha256 92cf86bf97701495e5dd1944c3ca868dcc53d76ad255e73aee32d0a18c6a237b 10 tests/0 failures. Failing p04StageSealAndDirectoryChangesDeniedWithoutRepair(), at line 103, SQLite CHECK 275: nonempty display_name requires provenance DECLARED_BY_USER. Failure happened while injecting a test adversarial row, before exercising pointer admission. All other P cases and T/G/E XML passed. Preserve original red.

## B2
Actual schema RealityStore.kt profile_state allows nonempty name and DECLARED_BY_USER, revision nonnegative. E05 earlier B2a caught its injected malformed SQL inside assertThrows, which proved rejection but not success of the attempted mutation. Do not claim E05 independently proved row tampering. Correct the coverage within the already approved B2b P04 exact route: perform a valid synthetic mutation setting name, provenance and revision, checkpoint, read it back and mark completion. Test both before seal during real builder and after seal before pointer. Preserve WAL and directory/member replacement cases.

## B3
Use existing BundledSQLiteDriver/checkpoint pattern G09, no DB/schema changes, no disabled constraint, no data fixtures beyond isolated fault. SQLite constraint is working as designed. https://sqlite.org/lang_createtable.html#check_constraints

## B4
Same human-authorized R3-B2b exact5 unchanged (workflow expects five permission paths; actual code delta ONLY v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5BetaGenesisFirstPointerTest.kt). No B2a test file change outside exact5; coverage recovery in P04. Reissue READY separately after this guard, preflight exact5 and run exact directed 40 without lowering checks.

## B5
GO corrective test only: verify real synthetic SQL commit outside expected failure or explicitly assert injection completed and no seal/pointer created. Keep all engine, custody, permissions and writer semantics unchanged; B7 remains pending. No data real, production, G15, Android, Auto/Noche.
