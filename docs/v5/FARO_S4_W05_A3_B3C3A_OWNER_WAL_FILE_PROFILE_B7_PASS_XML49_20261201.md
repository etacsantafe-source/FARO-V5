# FARO V5 — W05-A3 B3C3A perfil estructural original WAL — B7 PASS XML49

Fecha Argentina 2026-12-01. Rama `work/s3-night-20261102`, unidad `S4_W05_A3A1C4J2S1B1D2B0B3C3A_OWNER_WAL_FILE_PROFILE_READONLY_DEV`.

**B7 PASS acotado: Linux/JDK21 DEV, metadatos de cinco ficheros originales bajo un owner cooperativo ya adquirido.** No hay prueba SQLite WAL física ni fingerprint del contenido, PRE/POST real, C4J1 migrado, CAS, cambio de puntero, SQL16 ACTIVE o permiso de producción.

## B7 — auditoría independiente, SHA y pruebas originales

- B1–B5 diferencial: `docs/v5/FARO_S4_W05_A3_B3C3A_OWNER_WAL_FILE_PROFILE_B1_B5_20261201.md`, blob `8412df3e7a8822b7dbfb162593c9b0c279d25621`; checkpoint `bd7194ebf1d2be9bcb1bdf4472f74f60dde70980`; guard preauditoría `46570998115` completed SUCCESS.
- READY exact3 separado: checkpoint `d2cce86b94627fb6ab55ffe784ac9f9054180ad8`, guard `46571171678` completed SUCCESS. Permiso sólo para el owner Maintenance, su suite JVM existente y workflow nuevo; preflight en CI `FARO_PROTOCOL_PREFLIGHT_PASS` sobre HEAD padre y unidad exacta.
- Código B6 `88b21fdca5aad654b00aa4eef1fb8011d137cf24`: GitHub diff **exactamente 3 rutas** conforme al permiso, mensaje con `FARO-UNIT:S4_W05_A3A1C4J2S1B1D2B0B3C3A_OWNER_WAL_FILE_PROFILE_READONLY_DEV`. 
  1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt` blob `00a2c57924ab6c199650d07832d3595a6ef05e0b`: `observeOriginalWalFileProfileDevOnly` bajo mismo gate/owner, observación B3C1 VALIDATED origin/ABSENT, SecureDirectoryStream y NOFOLLOW, fileKey y nlink, cinco DB existentes no vacías, WAL metadata <=32 y SHM acotada, rechazo journal, revalidación. Retorna sólo nombres/tamaños; no abre SQLite ni hace CREATE, no expone FileLock.
  2. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt` blob `45049bcd6f09ef9e6c0b9693760d4d7f293060b2`: nueve casos nuevos `b3c3a`, conserva las 40 pruebas preexistentes B3B2/B3C0/B3C1 sin modificación.
  3. `.github/workflows/faro-v5-s4-w05-a3-b3c3a-owner-wal-file-profile.yml` blob `fd2377bdbaa83988289272422af30b7379efe164`: preflight exact3, Java21, Gradle directed test, parser de XML original y artifact aun en fallo.
- Guardia B6 `46571435123` **completed SUCCESS** sobre SHA exacto `88b21fdca5aad654b00aa4eef1fb8011d137cf24`, sus 14 autocontroles y validación del commit funcional/permiso.
- CI dirigida `46571435269` **completed SUCCESS** sobre SHA `88b21fdca5aad654b00aa4eef1fb8011d137cf24`, job `142383272927` completed SUCCESS. Preflight del padre READY PASS, `:maintenance:test` `BUILD SUCCESSFUL`. Verificador de XML original imprimió `B3C3A_ORIGINAL_XML_9_NEW_40_IMPACTED_PASS_49_OF_49`.
- GitHub Actions artifact `15450771498` nombre `faro-b3c3a-wal-file-profile-original-xml-49` 1492 bytes; digest SHA256 `7030e494c45dc7acc81a7861949f1e75a7141cdfbb1f454ea69f577d259fae3f`. ZIP descargado y verificado **independientemente** en contenedor; hash coincide. Contiene exactamente un original JUnit XML `TEST-ar.com.faro.v5.maintenance.Sql16DevOwnerOperationPhaseBindingT2Test.xml`. XML `tests=49,failures=0,errors=0,skipped=0`, nombres únicos, distribución exacta **16 B3B2 anteriores + 12 B3C0 anteriores + 12 B3C1 anteriores + 9 B3C3A nuevos**. No se reclaman los 40 como nuevos.
- Workflows anteriores disparados por archivo compartido tuvieron job SKIPPED esperado `46571435116` B3B2, `46571435140` B3C1, `46571435150` D2A, `46571435136` B3A y `46571435127` B3C0. SKIPPED no equivale a test PASS.

## Riesgo residual y siguiente cadena

El método nuevo observa un perfil **estructural** y metadata de DB/WAL sin escritura, no content fingerprints ni ejecución SQLite. El host `closedDevHost` es cooperativo, FileLock advisory; `SecureDirectoryStream` + relectura no garantizan una foto atómica contra escritores no cooperativos ni corte de energía. Symlink/hardlink, ficheros faltantes, WAL material, journal sidecar, puntero ajeno y host revocado se rechazaron en los nueve tests.

**Siguiente B1–B5 diferencial D2B0 (subunidad siguiente):** cotejar fingerprint real de cinco DB y WAL physical read bajo único owner sin constructor `DurableRecordDirectory` que crea directorios, luego preparar PRE/POST auténticos; D2B1 C4J1 migración solo después del puente real probado. Ningún READY heredado. D2B2 host/crash, S1B2 cinco escritores CAS ID-only, S1C fase, S1D/E recovery y Android siguen NO-GO. No activar V2 productiva, SQL16 ACTIVE, pagos, Apply, stock real o Auto/Noche; `main`/V4.4 intactos.

Cierre de permiso B3C3A a BLOCKED, B7 evidencia propia, escritor CAS liberado antes de validación final de checkpoint. Guard final documental obligatorio; si no verde, B7 permanece provisional hasta resolver.
