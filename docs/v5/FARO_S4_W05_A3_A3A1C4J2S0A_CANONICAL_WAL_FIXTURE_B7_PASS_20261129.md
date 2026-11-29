# FARO V5 — W05-A3A1C4J2S0A B7 PASS · canonical SQLite16 WAL fixture (test-only)

Fecha local 2026-11-29. Unidad `S4_W05_A3A1C4J2S0A_SQL16_CANONICAL_RO_WAL_FIXTURE_DEV`. Código SHA **`9c84cbabb9ac703e94340a9983d1eae951471296`**. B7 SCOPED, no S0 ni S1.

## B7 — auditoría final independiente
- B1–B5 preaudit original `docs/v5/FARO_S4_W05_A3_A3A1C4J2S0A_CANONICAL_WAL_FIXTURE_B1_B5_20261129.md`, blob `63a6b242103cc6ee69a49b0e0e80aa0cebcf5a22`, guard documental `46265395640` **SUCCESS**. Permiso padre `d5ad38dd38a13edfc0f3daad3be0d42ad4b5108a` **READY exact2** test+workflow; workflow ejecutó preflight real **PASS**.
- Diff del código `9c84cbabb9ac703e94340a9983d1eae951471296`: solo dos archivos nuevos (test `FaroV5Household16CanonicalWalProbeTest.kt`, blob `9deee3983aff50266c72c0f2ca27d1b0683e98f9`; workflow `faro-v5-s4-w05-a3a1c4j2s0a-canonical-wal-probe.yml`, blob `9188f20164cd4362b10fab3857986cc75be3fa45`). Ningún `v5/**/src/main/**`, repos histórico, `main`, Android APK, teléfono, ticket de runtime o migración tocados.
- CI dirigida SHA exacto `46265674673` **COMPLETED SUCCESS**; job `141354974058` SUCCESS. Gradle `:store:generation:test --tests ar.com.faro.v5.generation.FaroV5Household16CanonicalWalProbeTest` **BUILD SUCCESSFUL**. Paso que leyó XML JUnit original, independiente de los logs Gradle: **`S0A_CANONICAL_WAL_FIXTURE_XML_PASS (3, 0, 0, 0)`**. Artefacto XML original id `15311603894`, 654 bytes, subido correctamente.
- Guardia código `46265674561` **COMPLETED SUCCESS**, run para SHA exacto. Writer observado RELEASED epoch 2361 antes de auditoría; se debe liberar epoch2362 tras checkpoint y reconfirmar en remoto.

## Alcance probado (3 tests JUnit originales)
1. `c4j2s0aRealCanonicalWalOpenPreservesMainBytesSql15AndValidatedJournal`: construye la fixture real de J1 y abre las cinco bases del **mismo stage SQL16 canónico físico de @TempDir**, no scratch, con `BundledSQLiteDriver SQLITE_OPEN_READONLY|SQLITE_OPEN_NOFOLLOW`; requiere version, quick_check, foreign_key_check, Kitchen; comprueba hashes de DB antes/después idénticos, aparición de sidecars WAL/SHM sin frames >32 bytes, puntero SQL15 y journal `VALIDATED`. El fingerprint SEALED `fingerprint(false)` y el re-open J1 previo rechazan ahora el stage por sidecars, evidenciando la dependencia exacta del recibo.
2. `c4j2s0aSymlinkedCanonicalSidecarRejectedBeforeRead`: symlink -wal rechazada, Reality sin alteración, SQL15 intacto.
3. `c4j2s0aFullPointerAbaRejectsPhysicalReadWithoutSidecars`: ABA del puntero completo rechaza la apertura y no crea sidecars.

## Límites y decisión
**PASS SOLO DE FACTIBILIDAD DEL DRIVER Y TESTS DEL FIXTURE.** No demuestra recepción durable ni seguridad de recuperación ante crash parcial; no entrega `GenerationPreSwitchAdmissionPort`, no certifica SQL16 ACTIVE, `start/recover/rollback`, ni un reader productivo. El SQL16 original de producción nunca fue abierto aquí; los sidecars pertenecen a `@TempDir` aislado. No autoriza nuevo READY por herencia.
Siguiente: **C4J2S0B** diseño e implementación por permiso propio de recibo durable WAL phase-aware (INTENT/VERIFIED) firmado contra J1 ticket, full SQL15 pointer, hashes de cinco DB, manejo de crash entre aperturas, sidecars sin frames y pruebas de host preSwitch real. Después, solo tras B7 S0B, C4J2S1 switch/recovery/rollback independiente.

**B7 RESULT=PASS_SCOPED_TEST_ONLY.** Consumir permiso S0A a BLOCKED. SQL16 ACTIVE, V2 productiva, stock real, pagos, Auto/Noche y G15 quedan OFF.
