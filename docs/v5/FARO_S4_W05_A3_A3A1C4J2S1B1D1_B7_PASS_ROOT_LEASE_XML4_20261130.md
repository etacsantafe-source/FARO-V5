# FARO V5 — S1B1D1 B7 PASS (sólo caracterización de identidad root lease)

Fecha Argentina 2026-11-30. Rama work/s3-night-20261102. Código SHA 999774299a05ecb4de23ea1671fd4a7d7341cf7c.
Unidad S4_W05_A3A1C4J2S1B1D1_ROOT_LEASE_IDENTITY_PHYSICAL_PROBE_DEV.
**B7 PASS limitado a cuatro pruebas JVM físicas de caracterización de riesgos; NO certifica CAS de puntero, owner de producción ni SQL16 ACTIVE.**

## B7 — evidence, diff, guardia y XML original

- Preauditoría B1–B5 docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D1_ROOT_LEASE_IDENTITY_PROBE_B1_B5_20261130.md (blob e1883eaf6413079ac62d7cd32ac40f179cb8d598), guard 46413473091 SUCCESS. Permiso READY exact2 separado en parent 24044a090a62b5d2b4acde30b77ea6a135b4e2e7; guard del permiso 46413632825 SUCCESS.
- Compare GitHub parent 24044a090a62b5d2b4acde30b77ea6a135b4e2e7 -> commit 999774299a05ecb4de23ea1671fd4a7d7341cf7c: exactamente un commit, dos NUEVOS archivos, ninguna ruta src/main, Android o base real:
  1. v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16RootLeaseIdentityProbeT2Test.kt, blob d7b3b535671ba13a179db579254e85ff63fc7e0a.
  2. .github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d1-lease-identity.yml, blob a3b0fbececb6dd6d784bb78a32e6a72fa6fbb5af.
- Guardia de commit de código 46413902978 SUCCESS sobre SHA 999774299a05ecb4de23ea1671fd4a7d7341cf7c. CI Actions 46413903146 SUCCESS sobre el MISMO SHA, job s1b1d1-lease-identity completed/success; preflight READY exact2, Gradle de suite específica y verificación del XML original todos SUCCESS.
- Artifact original GitHub ID 15374479609 (w05-a3-s1b1d1-root-lease-original-xml) descargado y abierto como ZIP. Contiene un solo XML TEST-ar.com.faro.v5.maintenance.Sql16RootLeaseIdentityProbeT2Test.xml. Hash SHA256 del XML sin comprimir: 7433d70ea095047f6bce56f4c80fb674a1f77f1d7e892f41c66523fcc75be8ac. Elemento testsuite: tests=4, failures=0, errors=0, skipped=0; cuatro nombres únicos:
  - s1b1d1HardlinkAliasesLockInodeAndViolatesSingleLinkRule()
  - s1b1d1ForeignLeaseAndOtherRootOwnerCanSatisfyShapeOnly()
  - s1b1d1RenamedLiveLockLeavesOldLeaseButChangesCanonicalPath()
  - s1b1d1IndependentMaterialGatesDoNotFenceEachOther()
- System-out originales del XML:
  - S1B1D1_HARDLINK_NLINK_ALIAS_PHYSICAL_OBSERVATION
  - S1B1D1_COLLAGED_LEASE_SHAPE_NOT_ROOT_OWNER_IDENTITY
  - S1B1D1_PATH_REPLACEMENT_LEAVES_OLD_LEASE_VALID
  - S1B1D1_SEPARATE_MATERIAL_GATES_ARE_NOT_SAME_AUTHORITY

## B7 — hallazgos y límites de seguridad

1. **Collage de identidades observado:** un objeto lease auténtico sobre archivo extra y un root lock distinto retenido en la misma JVM satisfacen dos hechos independientes (canal/lease válido y OverlappingFileLockException al sondear root). Eso NO prueba que el lease suministrado sea el dueño root. No se llamó ni forzó a escribir la API READ_ONLY de FileSql16WalIntentLedger; no afirmar exploit ni bypass material de esa API. Sólo fundamenta prohibir usar ese patrón como autoridad del futuro CAS.
2. **Reemplazo de path físico:** en el filesystem Linux probado, se renombró el archivo root.lock mientras se retenía su FileLock; lease antiguo continuó válido y un archivo nuevo en la ruta original admitió otro lock. La liveness de un lease no demuestra que el fichero actualmente seleccionado por el path sea el mismo.
3. **Hardlinks:** crear un alias incrementó unix:nlink a 2 e isSameFile siguió true; al eliminar alias volvió a 1. La condición de single-link no debe eliminarse en una migración sin prueba.
4. **Gate:** dos SingleProcessMaterialWriteGate distintos permiten que uno acepte una escritura mientras el otro mantiene quiescence; la instancia del gate no constituye una credencial global.
5. Observaciones limitadas al Linux runner Ubuntu/JDK21 y archivos @TempDir. No incluyen G15 Android, corte eléctrico, reemplazo contra writers no cooperativos, ticket real RESTORE, fase SWITCH_PREPARED, cinco SQLite SQL16, reentrancia de aplicación ni prueba de publicación exacta. S1B1D2 y S1B2 NO-GO; no desactivar protecciones.

## B7 — disposición y siguiente

S1B1D1 B6/B7 PASS de CARACTERIZACIÓN DEV XML4/4 original y guardia verde; consumir READY y dejar permiso BLOCKED en el checkpoint de cierre, con último code_review de esta unidad. El writer se libera con CAS remoto, después del checkpoint; no mantenerlo durante CI.

Siguiente S1B1D2 B1–B5: diseño por subetapas de dueño root unificado en Maintenance, sin factory falsificable ni segundo lock en C4J1; evaluar path replacement, no-replace, durabilidad/crash, root lease identidad, migración de C4J1 y compatibilidad; después S1B2 cerrar los cinco CAS legados. No emitir READY ni B6 src/main sin nueva preauditoría, guard y permisos propios. SQL16 ACTIVE, V2 productiva, Apply, pagos, stock real, Auto/Noche, G15 OFF.
