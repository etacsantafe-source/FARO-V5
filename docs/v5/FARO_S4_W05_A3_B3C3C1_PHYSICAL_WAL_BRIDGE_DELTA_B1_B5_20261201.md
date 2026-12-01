# FARO V5 — W05-A3 B3C3C1: lectura WAL física owner-bound B1–B5 diferencial
Fecha: 2026-12-01. Baseline: 98a272e257487f27f2d7be827d1897436613a4ad. Estado: B5 NO-GO funcional; NO READY; B6/B7 NOT_RUN para esta unidad.

## B1 — Evidencia viva
- B3C3C0 B7 PASS acotado 65/65 XML originales (8 nuevos, 57 regresión), CI 46573752519 y guard 46573752546 sobre código a45ffc98e63152367782ea0517e7bec2c4e604ad. SHA de fuente/target SQL15 no equivale a WAL físico. NO repetir sin cambios impactados.
- FileSql16DevRootLeaseOwner.kt blob 1e0cc71a2b2a5c81b4c0af6f5b79f96034dedba0: acquireExistingReadTreeDevOnly requiere root/lock preexistentes; verifica mismo FileLock, nlink, fileKey, envenena al detectar drift. closedDevHost sigue siendo sólo predicado cooperativo.
- FileSql16DevExistingRecordSnapshotReader.kt blob 0c5b055b3bfebed21ebcb75d7f95b5c65051b316: SDS+NOFOLLOW, J1/INTENT/journals y fence originales; falta testigo histórico completo ticket+fence del SQL15 previo.
- FileSql16WalIntentLedger.kt blob 27eda54f71aa8b465fd7aa937af4ed4400b9fd77: BorrowedOriginalIntentScopeDev recibe canal y lease crudos; no transformar ese préstamo en autoridad nuevo owner.
- FaroV5Household16Evidence2DevJournaledCutover.kt blob 54a708b51616d2744ae121b65c0e563da8b7e74d (store/generation): acquire abre root FileLock con CREATE y retiene channel/lease; no migrado a Maintenance.
- FaroV5GenerationStoreGraph.kt blob 576f731a3bf3dbd0c84f1c9a147382be6556fb53: lectura physical usa FileStorageGenerationLayout(root).requireStaged; su constructor ejecuta Files.createDirectories(generationsRoot), incompatible con la promesa estricta no-mkdir.
- ActiveSqlitePreflight.kt blob 6a4e910ffc12414188649c22f45f32e0da5ea2ab: cinco DB, BundledSQLiteDriver READONLY|NOFOLLOW, quick_check y foreign_key_check; SQLite WAL puede crear sidecar -shm/-wal. RealityHousehold16KitchenRowsPort.kt blob 9f4b0c8fdc05d72e2984e0df77ef065c880dc277 usa READONLY|NOFOLLOW, query_only, BEGIN DEFERRED.

## B2 — Comparación/reuse
V4.4 sólo informa UX Cocina; no copiar lease/CAS/WAL. Reutilizar owner Maintenance, gate quiesced, pointer completo sequence+generationId, ticket J1+INTENT, source/target originales, journal anterior COMPLETED accepted, perfil WAL, 5 nombres WORKSPACE_V2, suites S0B1 físico previas. No duplicar owner, ledger, receipt ni repetir B3C3A XML49, B3C3B XML57, B3C3C0 XML65.

## B3 — Investigación y decisión
A) Ledger acquire/borrowed raw FileLock: DESCARTAR, mantiene canal transferible/owner legacy. B) Graph físico sin refactor: DESCARTAR para lector no mutante debido a FileStorageGenerationLayout y posibles sidecars. C) immutable=1 para activo WAL: DESCARTAR, puede ignorar frames comprometidos. D) CANDIDATO: scope opaco efímero no transferible bajo owner Maintenance y fixed reader SQLite real de cinco DB, sin FileLock exportado ni callback genérico que pueda escribir. Verificar FULL pointer, operación, source+target, fase, historical ticket/fence, owner y root antes/después. Ninguna API publicada como PRE/POST/Apply/CAS.

## B4 — Secuencia técnica
B3C3C1A: aislar prueba de lectura física source SQL15 y target SQL16 + datos WAL reales sin mkdir ni CREATE, con sidecars preexistentes; inspeccionar todos los constructores SQLite y sus efectos de metadatos. B3C3C1B: puente exacto de reader fijo owner-bound sin raw lease, integrar lectura histórica de ticket/fence previo; no adelantar D2B1.
Rutas candidatas, NO autorizadas: v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt, FileSql16DevExistingRecordSnapshotReader.kt, v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt, v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/ActiveSqlitePreflight.kt y RealityHousehold16KitchenRowsPort.kt, nuevos tests de maintenance/generation y workflow dirigido exacto. Fijar rutas definitivas y su permiso después del B5 propio y guard documental.
Negativos exigidos: source/target cinco DB, WAL con committed frames, sidecars faltantes/alterados, schema/user_version, FK/quick_check, root swap, symlink, hardlink, change fileKey, closed-host revocado, operación ajena, pointer ABA, J1/INTENT distinto, prior ticket/fence ausente, fase != VALIDATED, previo no COMPLETED+accepted, scope expirado, relectura sin mutación de tree (incluidas fechas/bytes/sidecars), ningún cambio pointer/journal/receipts.

## B5 — Dictamen
NO-GO B6 B3C3C1 global y NO-GO D2B1: no está acreditada ruta original SQLite5 sin CREATE/mkdir/sidecar mutation, ni ticket+fence SQL15 histórico completo, ni scope owner con identidad independiente del predicado host. Tests nuevos y CI NO EJECUTADOS. Sólo autorizar cambios funcionales por unidad, B5 condicional acreditado + guard SUCCESS + READY exacto + preflight.
SQL16 ACTIVE OFF, CAS pointer NO-GO, Apply/stock real/pagos/V2 productiva/Auto/Noche OFF; main y V4.4 sin tocar.