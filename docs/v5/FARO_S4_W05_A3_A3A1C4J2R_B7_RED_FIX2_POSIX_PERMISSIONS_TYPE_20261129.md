# FARO V5 — C4J2R B7 RED_FIX2 · PosixFilePermissions Kotlin type

## B7 — compiler failure, NO XML, no B7 PASS
- Previous C4J2R RED_FIX1 code `727dbeb9c43b4248a5a6ca89256156e03281784b` (Graph + directed workflow exact2) had protocol guard `46259422514` SUCCESS.
- Scoped CI `46259422299` FAILED before JUnit on `:store:generation:compileKotlin`: `FaroV5GenerationStoreGraph.kt:1377` argument type mismatch: `String` passed to `PosixFilePermissions.asFileAttribute` expecting `Set<PosixFilePermission>`. **0/5 tests NOT_RUN; no original XML**. Never treat the earlier 4/5 failure as a PASS.
- Exact fix: construct permissions as `PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------"))` (Kotlin JVM standard API). No change to the sealed candidate scratch-copy architecture, J1 ticket, source SQL16 contents, contracts or tests.
- Current prior RED_FIX1 document `docs/v5/FARO_S4_W05_A3_A3A1C4J2R_B7_RED_FIX1_WAL_READ_SIDECARS_20261129.md` continues to govern the stage-sidecar safety contract.

## B2 — comparison
- Do not replace explicit private `0700` attributes with platform default. The first helper needs a permissions **set**, not an octal permission String.
- The database reader and five-store schema preflight remain unchanged; this is a compile-only Kotlin call correction, not proof of WAL behavior.

## B3 — alternative decision
- Apply `PosixFilePermissions.fromString` wrapped by `asFileAttribute` in the single Graph route; no new dependencies or permissions.
- Update the scoped workflow (second allowed route) to pin parent previous-code SHA `727dbeb9c43b4248a5a6ca89256156e03281784b` and two-path RED_FIX, preserving original exact5 XML gate.

## B5 — scope and stop
- Keep prior B1-B5 plus RED_FIX1 scratch safety analysis; repeat no historical units.
- Only Graph + C4J2R workflow change; exact preflight, guard and JVM 5/5 original XML required. If any compiler error or test failure, record an independent RED_FIX before another code change.
- Do not touch Reality Kotlin, original five tests, SQL16 ACTIVE, selected pointer, cutover/recovery, stock real, V2 productiva, pagos or Auto/Noche.
