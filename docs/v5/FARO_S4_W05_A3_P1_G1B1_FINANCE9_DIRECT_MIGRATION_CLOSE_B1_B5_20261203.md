# FARO V5 · G1B1 · Finance9 migración SQLite de target STAGED
## B1 — Delta
El B7 de preparación Finance9/Aux4 ya retiene un root lease ante StoreCloseUnverified procedente de la preparación. La rama Finance9 (no Aux4) migra sólo la copia a través de RealityFinance9StagedFilePort. Su único open READWRITE bare es alcanzable desde FaroV5Finance9DevStagePreparation y ClosedHousehold12DevMaintenance. RealityFinance9SealedReadPort y RealityFinance9StagedRowsRestorePort ya tienen tracking. No confundir una apertura sobre target STAGED con scope de escritura sobre el origen; no repetir las unidades Finance9/Aux4 certificadas.
## B2
Reutilizar trackBundledResources, excepciones tipadas y fences/lease ya probados. Mantener flags, statements, bytes del origen, full pointer y directorios existentes. V4.4 no aporta esta secuencia. No introducir otro writer ni un port externo.
## B3
Trackear el propietario directo de la migración STAGED8→9. El fracaso nativo de cierre se propaga tipado hasta el runtime dueño de ese lease, sin publicar otra autoridad. Probar la ruta normal bajo FileDevRootLease real en fixture: cinco DBs, journal VALIDATED sin ACTIVE, misma identidad de puntero y bytes de origen, otro gate denegado hasta cierre/release legítimo. El wrapper nativo se reusa; no afirmar fallo nativo por el test de integración positivo.
## B4 — Exact3
Unidad `S4_W05_A3_P1_G1B1_FINANCE9_DIRECT_STAGE_MIGRATION_CLOSE_DEV`:
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityFinance9StagedFilePort.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Finance9DevStagePreparationTest.kt`
- `.github/workflows/faro-v5-p1-g1b1-finance9-direct-migration-close.yml`
18 XML: 7+1 Finance9DevStagePreparationTest y 10 Finance9DevCutoverRuntimeTest, incluyendo proceso competidor ya integrante de la suite afectada. Java21/Linux DEV. Sólo casos pertinentes y originales; no repetir otros paquetes ni activar.
## B5
GO condicional después de B7 H10 archive, guard documental SUCCESS, READY exact3 y preflight. Revisar al final el inventario integral G1B y sus límites explícitos; no autorizar G2 antes de su prueba. SQL16 ACTIVE, V2 productiva, Apply, pagos, stock real y Auto/Noche OFF; main/V4.4 intactas.
