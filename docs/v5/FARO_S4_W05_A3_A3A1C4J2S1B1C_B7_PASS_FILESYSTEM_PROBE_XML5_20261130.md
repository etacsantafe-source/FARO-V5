# FARO V5 — S4 W05 A3A1C4J2 · S1B1C B7 FINAL

Fecha local: 2026-11-30. Unidad: `S4_W05_A3A1C4J2S1B1C_ROOT_CAS_FS_CONCURRENCY_PROBE_DEV`.
**B7 PASS ALCANCE EXCLUSIVO DE CARACTERIZACIÓN DEV TEST-ONLY**: no es certificado de CAS seguro, ni autoriza SQL16 ACTIVE, rollback, bootstrap real, src/main, Android, V2 productiva o material writes.

## B7 — fuente, diff, CI y XML originales

- Rama `work/s3-night-20261102`, SHA código exacto `46bca5488f9054ee5cab726d0888dee5c9c4a1c1`. Baseline PRE-B6 `b6bc5098c96fa7b466112e51c95ab0fea7b74464`; compare GitHub = 1 commit, dos archivos **NUEVOS** exclusivamente:
  1. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16RootCasFilesystemProbeT2Test.kt`, blob `4c9d9d1f7672a26fddaacd54ce3ba91f6f0f199f` (5 @Test, helper subprocess en @TempDir).
  2. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1c-fs-probe.yml`, blob `d57b6a2ba6cd3a488da819efdf6a863400c3e143` (guard exact2, Java21, XML original).
  No src/main, ni manifest, DB productiva, scripts funcionales, ni instalación física. Permiso padre READY unit exact2 y guard confirmado.
- GitHub mandatory seven-block guard run `46408196014`, SHA `46bca5488f9054ee5cab726d0888dee5c9c4a1c1`, SUCCESS. El job preflight individual del workflow también SUCCESS.
- GitHub Actions CI run `46408196222`, SHA `46bca5488f9054ee5cab726d0888dee5c9c4a1c1`, SUCCESS, job `141811921622` SUCCESS; `BUILD SUCCESSFUL` y verificador explícito `S1B1C_PHYSICAL_PROVIDER_PROBE_XML_5_OF_5_PASS_NOT_CAS_SECURITY_CERTIFICATION`.
- Artifact **original JUnit XML** GitHub ID `15373182544`, `w05-a3-s1b1c-physical-provider-probe-original-xml`, descargado y abierto independientemente. Contiene únicamente `TEST-ar.com.faro.v5.maintenance.Sql16RootCasFilesystemProbeT2Test.xml`. Hash SHA-256 del XML **descomprimido**: `09196429932b087da6a3c5d9d3eb7f764019772d96ddc99bc419672d5ed2ce64`. Atributos: tests=5, failures=0, errors=0, skipped=0, time=0.723s. Cada testcase sin failure/error/skip, con nombre único:
  - `s1b1cAtomicMoveExistingDestinationIsOnlyAProviderObservation()`
  - `s1b1cIncompleteDurableRecordFailsClosedWithoutRecoveryOrPublication()`
  - `s1b1cCreateNewHasExactlyOneWinnerAcrossTwoRealProcesses()`
  - `s1b1cRootFileLockExcludesCooperativeDifferentJdkProcess()`
  - `s1b1cRootSymlinkAliasResolvesToSameCanonicalDirectory()`
- XML original `system-out`: `S1B1C_ATOMIC_MOVE_PROVIDER_OBSERVATION_REPLACED_NOT_NO_REPLACE_CERTIFIED` y `S1B1C_CANONICAL_PATH_OBSERVED_NOT_OWNER_PROOF`.

## B7 — interpretación adversarial

1. En este Linux Ubuntu/Temurin JDK21 runner, un proceso ajeno **que usa tryLock** observa BUSY mientras el dueño conserva `finance9-dev-root.lock` y ACQUIRED al liberarlo. Esto prueba cooperación local del filesystem, **NO obliga a un escritor que ignore FileLock**.
2. Dos JVM reales sincronizadas mediante barrera tuvieron exactamente **un CREATE_NEW y un FileAlreadyExists**, sin sobreescritura de los bytes ganadores. No equivale a publicación atómica de un registro de varios campos ni a fsync de directorio.
3. **ATOMIC_MOVE sustituyó el destino existente** en este runner. Por lo tanto `exists + move(ATOMIC_MOVE)` queda RECHAZADO como CAS no-replace, y sería incorrecto interpretar test PASS como protección.
4. El registro incompleto en @TempDir causó rechazo de lectura sin publicación; no demuestra política de crash/recovery ni integridad ante cortes eléctricos.
5. El alias symlink y raíz real resolvieron a la misma ruta canónica; no demuestra protección contra reemplazo de inodo, hardlinks, root impersonation o alias externos.
6. Estas cinco pruebas son **observacionales** y limitadas al entorno CI Linux. Android/G15 y filesystem real del teléfono NO PROBADOS. Tampoco fueron probadas la fase SWITCH_PREPARED, ticket original, recuperación idempotente, coordinación de todos los ID-only writers ni WRITE gate real.
7. Mantener S1B1 global NO-GO y S1B2 obligatorio antes de cualquier pretensión de CAS seguro. **No reejecutar S1B0 XML23** ni otras suites B7 certificadas sin motivo.

## Cierre y siguiente unidad

B1–B5: verificados con documento S1B1C previo `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1C_FILESYSTEM_PROBE_B1_B5_20261130.md`, blob `d0ce6b161be28e4dbac23fede4fa04c41e956481`, guard `46406598350` SUCCESS; READY exact2 emitido con guard `46406807830` SUCCESS. B6: implementado exact2. B7: PASS **sólo caracterización de proveedor** y XML originales 5/5, guard verde. Permiso READY se debe consumir y quedar BLOCKED en checkpoint documental. Writer sólo RELEASED después de verificar remoto, sin mantenerlo durante CI.

**Siguiente S1B1D (antes de código):** realizar B1–B5 de API DEV-only root-owned y probar cierre de acceso a los cinco writers ID-only, incompatibilidad de fases, no-replace y durabilidad; no READY ni B6 de S1B1D sin garantías adicionales y guard. S1B2 bootstrap/coordinator/rollback/recover se trata por permisos distintos. Productive V2, SQL16 ACTIVE, Apply, pagos, stock real, Auto/Noche y G15 OFF.
