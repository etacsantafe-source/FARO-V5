# FARO V5 — S4 W05 A3A1C4J2S0B1C0 · B1–B5 de inspección ligada a operación (DRY_RUN)

Fecha: 2026-11-29; rama `work/s3-night-20261102`; HEAD auditado `5a7c2076e9cc96a7cca1984059cb2ca294a006f1`.
Unidad **nueva y estrictamente menor**: `S4_W05_A3A1C4J2S0B1C0_SQL16_OPERATION_BOUND_ADMISSION_DRYRUN_DEV`.
**Estado original:** B1–B5 únicamente, NO READY, B6/B7 NOT_RUN. Prohibidos CAS de puntero, SQL16 ACTIVE, S1, rollback, material writes, Apply, stock real, pagos, Auto/Noche, V2 productiva. Esta unidad no se denomina `preSwitchAdmissionPort`, no devuelve booleano de apertura ACTIVE ni sustituye el S0B1C principal.

## B1 — brecha exacta
1. S0B1B PASS acotado con cinco lecturas reales y recibo durable `PHYSICAL_VERIFIED_DEV_ONLY`: código `36e4daa212d4f3b8a0ef19de15ccada17d8171ba`, CI `46295408942` original XML14/14; guard `46295408871`, checkpoint `aa7feea07948f14b201c8025ff5551f93e8f25de` guard `46295922385`. No repetir tests de S0B1B ni reabrir S0A/S0B0/S0B1A/J1.
2. S0B1C B1–B5 ya publicado en `docs/v5/FARO_S4_W05_A3_A3A1C4J2S0B1C_PRESWITCH_ADMISSION_RECOVERY_B1_B5_20261129.md` blob `cc0232b9ecd193a070309e22d04895d4190355e3`, guard `46305522438` y checkpoint `5a7c2076e9cc96a7cca1984059cb2ca294a006f1` guard `46305623057` SUCCESS; su B5 bloquea ampliar a ACTIVE/switch hasta pruebas reales.
3. `FaroV5GenerationStoreGraph.kt` blob `9355371613a097b5d2693445aed525417d3f24cd` tiene `verifySql16CanonicalPhysicalDevOnly` y `inspectSql16CanonicalPhysicalReceiptDevOnly`; ambas usan `FileSql16WalIntentLedger.observeCanonicalUnderIntent`, pero los llamadores pueden ejecutarlas en **dos leases separados**. Falta una sola operación de inspección que revalide recibo + cinco lectores canónicos + recibo dentro del **mismo** lease, sin otorgar autoridad.
4. `FileSql16WalIntentLedger.kt` blob `ee95c0de1b3e04ae196153a358598d752bc46df0` autentica operación, puntero SQL15 con secuencia, ticket J1, INTENT y cinco SHA bajo material gate/lease; `FileSql16WalPhysicalVerificationReceiptDev.kt` blob `3e2c6c8e4732228ea1b8a43c8c2cf03231a96ff9` tiene lectura `inspectOnly` fail-closed. El helper privado `captureCanonicalSql16OriginalUnderIntentOnly` ya abre los cinco DB físicos y Kitchen mediante SQLite READONLY/NOFOLLOW, nunca immutable=1; no reinstanciarlo ni modificar sus invariantes.
5. `GenerationPreSwitchAdmissionPort.canOpenAsActive(kind,targetId)` carece de operationId y puntero completo: **no** convertir el resultado de este dry-run en respuesta TRUE de ese puerto. El lector SQL16 ACTIVE16 y el switch siguen sin certificar.

## B2 — comparar y reutilizar
La V4.4 es referencia de presentación exclusivamente: no reutilizar su motor de DB. Reutilizar íntegramente S0B0 ledger, S0B1A lector físico de cinco DB, S0B1B recibo, J1 ticket, SQL15 predecessor, Kitchen seis secciones, ACL/guard y configuración offline. Sin acceso al sistema de producción ni cambio de identidad Evidence/Reality. El delta es exclusivamente *componer* comprobaciones existentes bajo un único fence; no escribir nuevos lectores/ledger/recibos.

## B3 — alternativas
Fuente SQLite `https://www.sqlite.org/wal.html`: lector RO WAL requiere reglas sidecar y una sesión de lectura no equivale a cambio ACTIVE.
- A) Devolver `true` con recibo anterior: DESCARTAR (autoridad falsa).
- B) Usar una copia scratch o `immutable=1`: DESCARTAR (no prueba original canónico).
- C) Componer `inspectOnly -> cinco-DB read -> inspectOnly` bajo un único `observeCanonicalUnderIntent`, con fence antes/tras cada frontera y sin publicar ningún artefacto: ADAPTAR, porque acota carrera y conserva rollback/cutover fuera del alcance.
- D) Cambiar interfaces de `ValidatedGenerationActivationCoordinator` o `FileActiveGenerationPointer` en esta unidad: DESCARTAR (no corresponde a dry-run).
- E) Resolver verdadero ACTIVE16/recovery y S1 en otras unidades B1–B5 propias: POSPONER.

## B4 — contrato mínimo y **3 rutas exactas** del piloto
La futura función `internal inspectSql16OperationBoundDryRunDevOnly(root,origin,stage,operation,gate,ownerAdmission,beforePhysicalRead={},afterPhysicalRead={})` vive en `FaroV5GenerationStoreGraph.Companion`. Abre ledger, exige INTENT original y `observeCanonicalUnderIntent`; dentro:
(1) `fence()` + `check(inspectOnly(...) == PHYSICAL_VERIFIED_DEV_ONLY)`;
(2) hook inyectable **solo para pruebas negativas**, `fence()`;
(3) `captureCanonicalSql16OriginalUnderIntentOnly` (cinco físicos, schemas exactos, Kitchen seis secciones);
(4) hook y `fence()`, `check(inspectOnly(...) == PHYSICAL_VERIFIED_DEV_ONLY)`, y `fence()`;
(5) retornar un enum interno `OPERATION_BOUND_DRY_RUN_DEV_ONLY`, NO booleano ni token de activación.
En todo momento SQL15 permanece seleccionado; no escribir sobre `FileBootstrapJournal`, ni emitir nuevo recibo, ni probar sistema Android. La falta de recibo exige STOP (no crear uno). `inspectOnly` está anidado en el mismo lease; no llamar a la API de Graph que adquiere un segundo lease.

Rutas **congeladas de B6** (NO READY hasta guard y autorización separada):
1. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt` (append de una función y enum internos; no alterar métodos certificados);
2. `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16OperationBoundDryRunTest.kt` (nuevo; fixture física original J1/SQL15/SQL16 via el test S0B1B ya certificado);
3. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s0b1c0-operation-bound-dryrun.yml` (nuevo; preflight parent READY exact3, directed JVM y JUnit XML original).

## B5 — prueba adversarial y STOP
Requisitos positivos: recibo S0B1B íntegro existente; mismo operationId, full SQL15 pointer, original SEALED SQL16 y five-store real WAL-aware; output enum inequívocamente DEV_ONLY; se conservan puntero, fase `VALIDATED`, `materialWritesAccepted=false` y replay-fence OFF; no archivo nuevo al ejecutar.
Negativos independientes: falta/corrupción de recibo (no fabricar); operación foránea; puntero sequence ABA; revocación owner antes/durante/después de lectura; root lease ajeno; sidecar WAL con frames, symlink de DB/journal, ticket/INTENT alterados; mismo enum jamás convertible en `canOpenAsActive=true` y no abrir SQLite tras reinicio sin nueva sesión/lease. Cualquier incertidumbre = STOP. Test y workflow confirmarán conteo real por XML; ninguna prueba histórica se repite por inercia. B5 no autoriza S0B1C general, ACTIVE16, CAS, S1 ni rollback.

**Disposición del diseño:** esta unidad puede evaluar seguridad de combinación under-lease de forma AISLADA con autorización individual exact3 después de guard; si falla, RED_FIX de esta unidad, no abrir permiso más amplio. **S0B1C principal sigue NO-GO** hasta reader ACTIVE16 real ligado al puerto/operación y recuperación verificada.
