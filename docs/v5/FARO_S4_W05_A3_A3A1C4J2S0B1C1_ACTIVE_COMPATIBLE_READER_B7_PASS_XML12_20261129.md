# FARO V5 — W05 A3A1C4J2S0B1C1 · B7 PASS · lector SQL16 ACTIVE-compatible READ_ONLY en DEV

Fecha local: 2026-11-29. Rama `work/s3-night-20261102`.
Unidad exacta: `S4_W05_A3A1C4J2S0B1C1_SQL16_ACTIVE_COMPAT_READ_PROFILE_DEV`.
**Disposición B7: PASS SCOPED DEV, XML original 12/12. NO SQL16 ACTIVE ni switch ni permiso preSwitch.**

## B7 — evidencia de código, CI y alcance final
1. S0B1C0 anterior B7 PASS 12/12, checkpoint `92e2c1770b52d1eba4aad0417de5370110002191`, escritor RELEASED epoch2384; no repetir.
2. Preauditoría B1–B5 de **esta unidad**: `docs/v5/FARO_S4_W05_A3_A3A1C4J2S0B1C1_ACTIVE16_READER_DRYRUN_B1_B5_20261129.md`, blob `cd8b44c2cf8985e2ff2ccd34c91524a14f4cf539`, commit `f7dbbc48d4b7b0b68b06a9e43aafb642b0950951`, guard documental `46316934696` SUCCESS.
3. Permiso READY individual exact5 `8b94e2398b4f34fd9660d7fa44e7b1aa1e65c8ca`, guard `46317121288` SUCCESS. Código B6 `1ecc69b869c2bf63cfc3bec7cfca6c39c97ce3a1`, cinco rutas exactas, commit verificado con `FARO-UNIT`. Guardia de código `46317222968` COMPLETED SUCCESS sobre el mismo SHA.
4. GitHub Actions CI dirigida `46317223224` COMPLETED SUCCESS, mismo SHA de B6, job `141516776448` COMPLETED SUCCESS. Logs originales leídos: `BUILD SUCCESSFUL in 2m 56s` y `S0B1C1_ACTIVE_COMPATIBLE_READ_XML_PASS (12, 0, 0, 0)`. El script de CI inspeccionó JUnit XML original, contó 12 nombres exclusivos `c4j2s0b1c1` y exigió cero failures/errors/skipped.
5. XML original preservado en artifact `15332497327`, `w05-a3a1c4j2s0b1c1-active-compatible-reader-original-xml` (878 bytes, no expirado al verificar). No asumir pruebas de Android/G15; el resultado certificado es JVM DEV exclusivo.
6. El checkpoint intermedio `ebc90f26da5b658510155c3299014296033ed8e3` tenía guard `46317467761` FAILURE por `STOP: previous code change has no B7 disposition`: preflight del código ya implementado con permiso READY mientras B7 todavía estaba pendiente. Esta condición es **esperada por protocolo fail-closed**; no se modifica ni el gate ni el código para eludirla. Esta disposición B7 y consumo READY permitirán la guardia final nueva. No declarar la guardia intermedia verde.
7. Writer del B6: RELEASED epoch2387; último checkpoint intermedio RELEASED epoch2388. Registrar B7, consumir el permiso, actualizar puntero, liberar writer del turno y verificar guardia final en SHA de cierre.

## Alcance funcional realmente certificado
- `RealityStore.kt` ofrece parámetro DEV opt-in `householdActive16DevReadOnly` con apertura SQLite `SQLITE_OPEN_READONLY | SQLITE_OPEN_NOFOLLOW`, sin URI `immutable=1`, bajo `MaterialWriteGate` y fence. La configuración por defecto sigue OFF. En constructor: query_only, validación SQL16, historial stock, seis tablas Kitchen, esquema/finanzas, integridad y foreign keys.
- Kitchen `captureConnectionForActiveReadOnly` reutiliza el lector de seis secciones sobre la **misma conexión/BEGIN DEFERRED**, sin exponer sesión a la app.
- `FaroV5GenerationStoreGraph.inspectSql16ActiveCompatibleReaderDryRunDevOnly` revalida S0B1B receipt y cinco DB físicos canónicos bajo el mismo root lease/J1/INTENT, abre temporalmente el lector activo-compatible SQL16 y compara Kitchen, vuelve a verificar el recibo, cierra todas las conexiones, y sólo devuelve enum `ACTIVE_COMPATIBLE_READ_DRY_RUN_DEV_ONLY` sin conceder autoridad.
- Pruebas positivas y negativas: dos lecturas idempotentes, recibo ausente, owner falso/revocado antes y después de sesión, operación ajena, ABA del puntero SQL15, WAL material, symlink, exclusión stage16 vs active-compatible16, y escritor stock incompatible. Ninguna prueba hace switch SQL16.
- El builder de RealityStore sigue implementando puertos generales, pero la apertura DEV de esta unidad es READ_ONLY físico y no se autoriza un host de Apply; NO se certifica aislamiento de runtime productivo, permisos de usuario ni API35.

## Límites y siguientes unidades
La unidad certifica **sólo apertura compatible**, no `GenerationPreSwitchAdmissionPort.canOpenAsActive`, no SQL16 realmente seleccionado, no `start/recover/rollback` de SQL16, no pointer CAS, no `SWITCH_PREPARED`, no reanudación/crash post-switch, no writes reales, no dinero/pagos, no stock real, no V2 productiva, no Auto/Noche ni APK/G15. La secuencia futura requiere **S0B1C2** para puerto/admisión ligado a operationId + puntero completo + lease en cada fase, seguido de **S1** con preauditoría separada para switching/recovery.

**B7 PASS SCOPED DEV.** Consumir permiso a BLOCKED (no heredar READY), actualizar pointer y verificar nueva guardia final; writer RELEASED.