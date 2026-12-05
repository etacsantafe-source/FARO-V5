# FARO V5 — W05-A3A1C4J2S0B1A · B7 PASS: SQL16 canónico físico bajo INTENT

Fecha local 2026-11-29. Unidad `S4_W05_A3A1C4J2S0B1A_SQL16_PHYSICAL_READ_UNDER_INTENT_DEV`. Código SHA exacto `c9766a82e58707cccff14d24a3ba235f39e658de`.

## B7 — evidencia de cierre real
- B1–B5 original: `docs/v5/FARO_S4_W05_A3_A3A1C4J2S0B1A_PHYSICAL_READ_UNDER_INTENT_B1_B5_20261129.md`, blob `961cac45039cc91ea440f2b0fc6fc71e3b4be574`, guard `46292530084` SUCCESS.
- Permiso de B6: `c34533454619ac6a179360bcbff48dfa14597f24` READY EXACT4 antes del commit, y guard permiso `46292638469` COMPLETED SUCCESS. Sin reutilizar el permiso S0B0.
- B6 SHA `c9766a82e58707cccff14d24a3ba235f39e658de` únicamente 4 rutas del permiso:
  1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16WalIntentLedger.kt` blob `ee95c0de1b3e04ae196153a358598d752bc46df0`;
  2. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt` blob `abac8f60e0cf8a71e7f21e0ce09313f32c10251e`;
  3. `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16WalIntentPhysicalReadTest.kt` blob `72e66dbd82aeb1322ad6fb54f89338e89522651d`;
  4. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s0b1a-intent-physical-read.yml` blob `1fb3c572725b7d84623d9d55ac5a1b49487635fc`.
- Guardia de código `46292825164` COMPLETED SUCCESS sobre `c9766a82e58707cccff14d24a3ba235f39e658de`. Workflow dirigido `46292825180` COMPLETED SUCCESS, job `141440048414` SUCCESS, preflight original `FARO_PROTOCOL_PREFLIGHT_PASS` contra READY padre; Gradle `:store:generation:test --tests FaroV5Household16WalIntentPhysicalReadTest` BUILD SUCCESSFUL.
- XML JUnit original independiente `S0B1A_CANONICAL_INTENT_XML_PASS (8, 0, 0, 0)`, artefacto `15323026703` (816 bytes). No reetiquetar fallos previos S0B0 como PASS ni repetir J1/S0A/S0B0.

## Alcance probado
- Ocho tests test-only con fixture original J1 generado por la cadena histórica, cinco SQLite SQL16 **en su ruta canónica real del @TempDir**. Comprueba esquema por `ActiveSqlitePreflight`, `quick_check`, `foreign_key_check`, seis secciones Kitchen por `RealityHousehold16KitchenRowsPort`, sin `immutable=1`.
- `observeCanonicalUnderIntent` mantiene el root lease y quiescencia de material writes durante todo el callback; su fence revalida SHA ticket J1, full pointer SQL15, journal VALIDATED, cinco hashes de DB, sidecars regulares y WAL sin frames. No crea registro nuevo, un único INTENT persiste.
- Pruebas dirigidas: éxito canónico, segunda inspección idempotente, crash inyectado tras una lectura física, WAL con frames rechazado, sidecar symlink, ABA de puntero, revocación de owner en plena ventana, root lease ocupado. No se creó ningún recibo VERIFIED, replay fence o activación.
- Cambios de DB main antes/después: idénticos en el fixture. Los metadatos WAL/SHM son observados y acotados, nunca borrados manualmente. SQL15 queda seleccionado y journal J1 VALIDATED.
- Ninguna verificación física Android G15, ni APK, ni prueba de arranque real: no extrapolar el PASS JVM.

## Límite obligatorio / siguiente dependencia
**B7 PASS ACOTADO A S0B1A**, NO S0B entero ni S1. `FileSql16WalIntentLedger` sigue exponiendo solo `Status.INTENT_ONLY`; no hay prueba de recibo durable `VERIFIED` atómico ante crash entre el último read y fsync. `GenerationPreSwitchAdmissionPort`, switch y rollback requieren proyecto/test y permiso separados.
Siguiente **S0B1B**: preauditoría B1–B5 propia para un recibo `PHYSICAL_VERIFIED` durable sólo tras cinco reads auténticos, resistencia a crash antes/después de persistir, trazabilidad sobre hashes y ticket/SQL15 full pointer, idempotencia y ataque con sidecars/concurrencia; no permitir fake callbacks que emitan VERIFIED. Hasta B7 de eso, SQL16 ACTIVE sigue OFF.

**DECISIÓN B7:** PASS SCOPED 8/8. Consumir permiso a BLOCKED, actualizar puntero, liberar writer CAS (epoch2374), y verificar guard final del checkpoint. V2 productiva, pagos, stock real, Auto/Noche y SQL16 ACTIVE OFF.
