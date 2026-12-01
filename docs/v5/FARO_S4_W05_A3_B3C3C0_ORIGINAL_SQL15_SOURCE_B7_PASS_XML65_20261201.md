# FARO V5 — W05-A3 B3C3C0: SQL15 source original five SHA256 B7 PASS XML65

Fecha Argentina 2026-12-01. Rama `work/s3-night-20261102`, unidad `S4_W05_A3A1C4J2S1B1D2B0B3C3C0_ORIGINAL_SOURCE_SHA256_READONLY_DEV`.

**B7 PASS acotado Linux/JDK21 DEV-only:** lectura SHA256 original de cinco DB SQL15 source bajo el único owner cooperativo, comparada con sourceHash autenticado de J1+INTENT y presencia del journal anterior RESTORE COMPLETED materialWritesAccepted. También revalida el digest del target B3C3B. **NO ES** testigo histórico SQL15 completo, SQLite WAL semántico, PRE/POST real, migración C4J1, SQL16 ACTIVE, CAS ni Apply.

## B7 — evidencia, SHA y XML originales

- Auditoría B1–B5 de esta subunidad: `docs/v5/FARO_S4_W05_A3_B3C3C0_ORIGINAL_SQL15_SOURCE_HASH_B1_B5_20261201.md`, blob `8e3d1c7117780c08dab6112695b5ebd18289f361`; checkpoint `496ed113baefff4261d9283f58b349cfbd31cf3d`, guard `46573326508` **completed SUCCESS**. Predecesor B3C3B B7 `39a5dcfa656415bc1e8c7cfc957687ab8be0bb37` guard `46573071715` SUCCESS, XML original 57/57; no repetir como nuevos casos.
- Permiso READY exclusivo exact4 emitido en `dc29dc60add2b1ec63fbaa25632a11beebca90d7`, guard `46573497906` **completed SUCCESS**; B6 preflight de ese parent `FARO_PROTOCOL_PREFLIGHT_PASS`.
- B6 código `a45ffc98e63152367782ea0517e7bec2c4e604ad` con `FARO-UNIT:S4_W05_A3A1C4J2S1B1D2B0B3C3C0_ORIGINAL_SOURCE_SHA256_READONLY_DEV`, exactamente cuatro rutas sin mezcla con docs/permit:
  1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevExistingRecordSnapshotReader.kt`, blob `0c5b055b3bfebed21ebcb75d7f95b5c65051b316`: DTO interno J1+INTENT añade `sourceHash` y `priorOperation` derivados del ticket original, sin nueva fuente de autoridad.
  2. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt`, blob `1e0cc71a2b2a5c81b4c0af6f5b79f96034dedba0`: `observeOriginalSourceFingerprintDevOnly`, revalida owner, selected source FULL, J1/INTENT, target hash B3C3B, journal anterior RESTORE COMPLETED+accepted, SDS, NOFOLLOW, nlink/fileKey, sidecars WAL de metadata y digest cinco DB source <=64MiB por archivo. Sin CREATE/mkdir ni SQLite.
  3. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt`, blob `7c47703fa13e33b3f67591e622107d6eb862d41a`: ocho pruebas nuevas B3C3C0, 57 anteriores afectadas.
  4. `.github/workflows/faro-v5-s4-w05-a3-b3c3c0-original-source-sha256.yml`, blob `5383527659ade3cf54ec4683fdc2353aa42f7735`: preflight exact4, JDK21, Gradle, verificador XML, artifact aun en fallo.
- Guardia obligatoria B6 `46573752546` **completed SUCCESS** sobre `a45ffc98e63152367782ea0517e7bec2c4e604ad`, sin reclasificar los workflows históricos SKIPPED como PASS.
- CI dirigida `46573752519` **completed SUCCESS**, job `142390987385`. Paso preflight exact4 PASS, Gradle `BUILD SUCCESSFUL`, verificador `B3C3C0_ORIGINAL_XML_8_NEW_57_IMPACTED_PASS_65_OF_65`.
- Artifact GitHub `15451148374`, nombre `faro-b3c3c0-sql15-source-original-xml-65`, ZIP 1763 bytes, SHA256 `c44c099c716e2ff6eabcfc9e3942a28b269672fd29e3847cd7787229b00968be`. **ZIP descargado y hash verificado independientemente**. Un JUnit XML original `TEST-ar.com.faro.v5.maintenance.Sql16DevOwnerOperationPhaseBindingT2Test.xml`: tests=65, failures=0, errors=0, skipped=0; nombres únicos, B3B2 16, B3C0 12, B3C1 12, B3C3A 9, B3C3B 8, B3C3C0 8. Ocho nuevos, 57 de regresión; no 65 nuevos.

## Alcance y siguiente tarea encadenada

Este C0 sólo acredita bytes de origen SQL15 que coinciden con J1+INTENT y journal prior RESTORE COMPLETED+accepted. **Falta** prueba original del ticket histórico SQL15 previo y fence, integridad física de WAL SQLite, cinco reopens bajo un scope intransferible, autenticación host no cooperativo y migración C4J1. FileLock advisory y fileKey de Path no son snapshot atómico frente a escritores externos. DTO de hash no es permiso ni receipt.

**NEXT B3C3C1**: tomar preauditoría unificada `docs/v5/FARO_S4_W05_A3_B3C3C_SOURCE_WAL_PHYSICAL_DEPENDENCY_B1_B5_20261201.md` y preparar delta B1–B5 para puente de lectura SQLite WAL físico real bajo Maintenance owner sin abrir otro FileLock ni instanciar un Ledger que cree directorios. El código actual de `FaroV5GenerationStoreGraph.inspectSql16ActiveCompatibleReaderBorrowedDevOnly` espera `BorrowedOriginalIntentScopeDev` del Ledger legacy; C4J1 sigue prestando `FileChannel/FileLock` raw. Reemplazar esa frontera por una capacidad no transferible y leer ticket/fence histórico previo antes de D2B1. **B5 global NO-GO** para C4J1, PRE/POST, SQL16 ACTIVE/CAS: no READY heredado. D2B1 B1–B5 adelantado en `docs/v5/FARO_S4_W05_A3_D2B1_C4J1_SINGLE_OWNER_MIGRATION_DELTA_B1_B5_20261201.md`, aún NO-GO.

Cierre B3C3C0: consumir READY a BLOCKED, registrar B7 PASS scoped, writer RELEASED y guard de checkpoint final obligatorio. `main`, V4.4, V2 productiva, pagos, stock real, Apply y Auto/Noche intactos/OFF.
