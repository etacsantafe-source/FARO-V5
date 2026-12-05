# FARO V5 — G1A B7 PASS acotado + matriz integral P1 B3
2026-12-01. Rama work/s3-night-20261102. Base f3bdaa00b20daa2acb4275388c61bbe2ba555469. Piloto integral aprobado por usuario y guardia 46756311290 SUCCESS sobre base exacta. NO permiso funcional nuevo.
 
## B7 — G1A cierre independiente
Unidad S4_W05_A3_B3C3C1C2_G1A_PACKAGED_MANIFEST_TEST_ONLY. B1–B5 blob c6a0e68d03b36267f394763313de7f4d106a46bd y guard 46728875637. B6 cf3a962a3110d56f09322f7a881f91b4a080361f: diff de una única ruta .github/workflows/faro-v5-s4-w05-a3-b3c3c1c2-g1a-packaged-manifest.yml con FARO-UNIT exacto; guard 46729539622 SUCCESS, CI 46729539685 job 142936754412 SUCCESS. ZIP original 15532232428 descargado y leído independientemente; SHA256 bd1ef3edd3a299d545f2e661a608f4fe7703efdaf8351a3157c4b181dafb984b coincide con digest de Actions. Contiene exactamente manifiesto, XML JUnit, inventory.json y reporte merger.
- AndroidManifest.xml SHA256 8a14532cfa03714fad3a2ad75a9658ca46812965062339e42b58b321cabec60c coincide con inventory (SHA de código exacto, variante v2CoreDev).
- TEST-G1APackagedManifestAudit.xml SHA256 de7ac3c656783eabdcb3a7353f3a412516d014b16b3a40e41f6812cb07a7bdb0. 4 tests únicos, failures=0, errors=0, skipped=0: backup/uses-permissions/export, proceso/isolatedProcess, launcher/componentes, package/Application/shared UID.
- Inspección directa: ar.com.faro.alpha.v2coredev, Application FaroV5V2CoreDevApplication, única Activity FaroV5V2CoreDevActivity MAIN/LAUNCHER exportada; sin receivers/services/providers/instrumentation ni override de proceso; allowBackup=false; no uses-permission. Declara una permission signature propia (no es uses-permission). debuggable=true.
- inventory.json SHA256 3f1af4bbabb393d6fefd356c0af5e7709aeee6b4a4f3f404e569b169fbbba237; merger report SHA256 0c948396123dfb734457a33e23438bb3677b16758ea82ea6f50445fa7348cc52.
**B7 PASS sólo XML empaquetado DEV.** No APK ni Android runtime instrumentado, no exclusión de writers, no certificación G1 global. Permiso consumido BLOCKED. No repetir los cuatro casos.

## B1 — P1 inventario diferencial y límites
Reusar contrato C1C2 OWNER_WAL_SAFE_INTEGRATION_B1_B5_NO_GO_20261201, inventario G1_ANDROID_WRITER_INVENTORY_DELTA_20261201 blob aaeb2a00b9d9c60cb8c7b8f1b5bfa3752c03b2ad, B7 multiwriter blob 45ff015b9e04a73ee201e397c5af270894c3f7d4 (XML7). G1A elimina hipótesis de componentes adicionales declarados en esa variante, no escritores internos/no cooperantes. Inventario por árbol exacto confirma FaroV5GenerationStoreGraph.kt blob 576f731a3bf3dbd0c84f1c9a147382be6556fb53, FaroV5V2CoreDevAuthority.kt d13a367b23df0da2a345bf41f5cabc42631049ab, RealityStore.kt fd9eac3e8d0c54214054e4b1e76867242200cec4, FaroV5FiveStoreBackupCapture.kt 5c6dd7f2ea2653170015ecb1a49770cdb9e6491f, FaroV5FiveStoreStagedRestore.kt 3d24c3a0ea3384ef34f312ff8309cfd051dbcc50; estas dos últimas son candidatos de revisión, no afirmación de write path activo. Inventario exhaustivo de cinco stores y llamadas aún incompleto.

## B2 — Reutilización
Mantener owner, tickets SQL14/SQL15, SDS, root lock, material gate y pruebas certificadas. V4.4 no aporta evidencia del manifiesto ni del conjunto WAL SQL16; reusar la comparación C1C2 anterior, sin repetir sus pruebas. No crear otro coordinator.
 
## B3 — Alternativas ya investigadas, delta
Referencias vigentes del contrato anterior: https://www.sqlite.org/wal.html ; https://www.sqlite.org/isolation.html ; https://www.sqlite.org/lang_attach.html ; https://www.sqlite.org/backup.html ; https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/SecureDirectoryStream.html . Reutilizar el contraste: SQLite readonly en source y hash doble solos DESCARTAR; barrera exhaustiva cooperativa y staging aislado ADAPTAR condicionada; backup por DB REFERENCIA, no atomicidad del conjunto. No se afirma nueva investigación externa en este cierre. G1B necesita verificación de call graph y prueba real; no inferirla del manifest. 

## B4 — P1 matriz integral de aceptación (una unidad por resultado, no por trámite)
| Subcaso | Resultado exigido | Estado |
|---|---|---|
| G1A | Manifest original, XML4, SHA y guard | PASS scoped |
| G1B | Matriz Reality/Evidence comercial/Evidence web/Auxiliary/Workspace; constructores, mutaciones, backup/restore, close; distinguir variante y tests; probar lock real, gate revocado, ABA, proceso nuevo y canales indirectos en JVM/Android API35 | OPEN, evidencia incompleta |
| G2 | Epoch de snapshot ligado a owner, full pointer, tickets, INTENT, replay fence, SDS/fileKey; invalidación por cambio/reinicio/revocación | Preparación condicionada a G1B |
| G3 | Copia descriptor-only a staging externo, 10 DB con WAL/SHM, quick_check, foreign_key_check, user_version, Kitchen y WAL-only data sin mutar source | Preparación condicionada a G1/G2 |
| G4 | Negativas interprocess, sidecar inesperado, ABA final, epoch drift, shutdown/timeout, host revocado, lock superpuesto, ticket ajeno; sin activación ni receipt nuevo | Agrupar con G1B/G2/G3 según dependencia demostrada |
| G5 | Auditoría integración owner y decisión binaria, con evidencia original G1–G4 | NO-GO |
 
Próxima unidad candidata P1-G1B: inventario completo + pruebas de exclusión de las cinco DB reales, un solo B1–B5 y CI agrupada; rutas exactas pendientes de inspección de constructores y tests existentes, máximo 20; no READY con rutas hipotéticas. G2–G4 pueden prepararse juntos en solo lectura, no integrar owner antes de aceptación previa. G5 no es un permiso implícito. Evitar suites repetidas y consolidar documentación cuando compatible. Métricas de este checkpoint: 1 commit documental previsto, 0 de código, 1 guard final por observar, 1 adquisición CAS prevista; tiempo/producción/espera CI no medidos=null; no computar ahorro todavía.

## B5 — disposición P1
NO-GO funcional hasta cerrar inventario y demostrar G1B. G1A B7 PASS no habilita SQL16 ACTIVE, PRE/POST, C4J1/D2B1, Apply, pagos, stock real, V2 productiva, Auto/Noche, G15 ni main/V4.4. El nuevo método queda guardado sin cambiar gate. Cerrar este checkpoint documental y liberar writer antes de CI; próxima acción inventario completo G1B y diseño de prueba agrupada verificable.
