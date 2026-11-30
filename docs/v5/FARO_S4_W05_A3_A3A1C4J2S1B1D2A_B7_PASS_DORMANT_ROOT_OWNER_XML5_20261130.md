# FARO V5 — S1B1D2A B7 PASS dormant root owner DEV-only (XML5)

Fecha local Argentina 2026-11-30. Rama work/s3-night-20261102.
Unidad S4_W05_A3A1C4J2S1B1D2A_MAINTENANCE_ROOT_OWNER_FOUNDATION_DEV. Code HEAD final 1edb27a3ae08c3d3277852ba31da4d1a17031586.
**B7 PASS EXCLUSIVAMENTE PARA OWNER ROOT DORMANT DEV-ONLY EN LINUX/JDK21.** No certifica CAS de puntero, C4J1 integrado, SQL16 ACTIVE, Android ni invulnerabilidad ante escritores no cooperativos.

## B7 — trazabilidad B1–B6, RED_FIX y XML original

1. Preparación B1–B5: docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D2A_ROOT_OWNER_FOUNDATION_B1_B5_20261130.md, blob ef8bd6644af3b246b2c0e5a8711f8095cfa88970, guard 46415711356 SUCCESS. Permiso READY original exact3 tras guard 46415916227 SUCCESS.
2. Primer código B6 commit 9ebb118efabe2963803d609f308a5cdb911781df: únicamente tres archivos nuevos: 
   - v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt, blob 060a5c55af8b9921c4ab98bb2ce3bdf3234ee2d4.
   - v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevRootLeaseOwnerT2Test.kt, blob a5aad3ef65bc404cfd0e862524a59f86d8363637.
   - .github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2a-root-owner-foundation.yml, blob inicial a75b245dfeb68ee007b1c3ae31efc6b16dba552d.
   Guardia original de código 46416182468 SUCCESS. CI 46416182707 FAILURE ANTES de Gradle: grep genérico compareAndSet confundió AtomicBoolean.close con CAS del puntero; sin XML, sin pruebas. Registro B7 RED_FIX en docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D2A_B7_RED_FIX1_CI_PREFLIGHT_GREP_20261130.md, blob bf6ee997522a50cd15e3de0409d045c7e7509dcf; ninguna certificación en ese primer intento.
3. Remediación permitida a la MISMA unidad, permiso READY exact1 workflow con B1–B5 de RED_FIX1. Guard del permiso corregido 46416485806 SUCCESS. Commit code FIX 1edb27a3ae08c3d3277852ba31da4d1a17031586 cambió sólo workflow, blob c0276246f1fb84179f96b9f93bd91df5a053fd71: preflight exact1 y grep restringido a APIs de puntero, no AtomicBoolean. Código Kotlin y test originales SIN CAMBIOS desde primer commit.
4. Guardia del commit FIX 46416706833 **SUCCESS** sobre SHA 1edb27a3ae08c3d3277852ba31da4d1a17031586. CI Actions 46416706825 **SUCCESS** en mismo SHA; job 141841133782 pasa preflight RED_FIX exact1, Gradle 5 tests y validación XML independiente. Artifact original GitHub 15377116631, faro-s1b1d2a-dormant-owner-original-xml, descargado y abierto directamente.
5. XML original descomprimido único TEST-ar.com.faro.v5.maintenance.Sql16DevRootLeaseOwnerT2Test.xml. SHA256 bytes originales **79781a324cd0348c2c0be7d9a213695277a8b5f2d316b03d536fc3c9c2c27628**. Tests=5, failures=0, errors=0, skipped=0; cinco testcases únicos:
   - s1b1d2aSymlinkRootAndSymlinkRootLockFailBeforeAcquisition()
   - s1b1d2aDevHostRevocationPermanentlyPoisonsOriginalOwner()
   - s1b1d2aRenamedRootLockPermanentlyPoisonsOriginalOwner()
   - s1b1d2aSecondOwnerDeniedAndRootReacquirableOnlyAfterClose()
   - s1b1d2aHardlinkIncreaseOfNlinkPermanentlyPoisonsOriginalOwner()

## B7 — decisiones de seguridad y límites

- El objeto FileSql16DevRootLeaseOwner mantiene por sí mismo un FileChannel/FileLock y no expone raw lock o method de publicación de puntero; garantiza las invariantes de su propia implementación cooperativa en Linux/JDK21 bajo @TempDir, no la exclusión productiva de FARO. Clase DEV-inactiva no enlazada a C4J1 ni app. Cerrar y reabrir raíces funciona sólo después de liberar el lock; dos owners del mismo root en la misma JVM no se admiten mientras el primero vive.
- Ante cambio del nombre de lock, hardlink inesperado o revocación de host, el check de integridad falla y la instancia no se rehabilita aunque el archivo/predicado se restaure. Se rechazaron alias de symlink en raíz y transport. Se verificó close idempotente.
- El fileKey se toma consultando un path Java NIO, NO el descriptor subyacente; no elimina carreras path-replacement durante adquisición ni atestigua fstat. El closedDevHost callback proviene de caller, no es una prueba no falsificable de que el runtime real esté cerrado. FileLock puede ser advisory y el guard de proceso solo cubre la instancia de SingleProcessMaterialWriteGate suministrada.
- No se probó corte eléctrico, commit/fdatasync/fsync del directorio, no-replace, durable full-pointer CAS, journal SWITCH_PREPARED, rollback, recuperación idempotente, las cinco rutas ID-only ni entorno G15. Por ello NO levantar NO-GO global S1B1D2, S1B2, S1C ni SQL16 ACTIVE.
- Los 5 tests son NUEVOS y distintos de S1B1D1 XML4/4 y S1B1C XML5/5, que permanecen certificados y no se repitieron.

## Disposición y continuidad

S1B1D2A **B7 PASS** (test de DEV foundation únicamente), consumido permiso READY, dejar status BLOCKED con last_code_review PASS para SHA 1edb27a3ae08c3d3277852ba31da4d1a17031586. Writer liberado con CAS y epoch verificada; guard posterior del checkpoint documental debe ser SUCCESS.

Próximo S1B1D2B B1–B5: auditoría del refactor mínimo que hace que C4J1 retenga exactamente esta instancia de root owner, sin adquirir otro lease, sin exponer raw lease a código ajeno y sin publicar pointer; revisar compatibilidad read-only borrowed WAL ledger, test fixtures/reentrancia, validación de identidad path/desc y requisito de host DEV auténtico. NO emitir READY funcional ni modificar C4J1 hasta tener criterio de entrada seguro y permiso propio. Después S1B2 cerrar las cinco rutas ID-only. SQL16 ACTIVE, V2 productiva, Apply, pagos, stock real, Auto/Noche, G15 OFF.
