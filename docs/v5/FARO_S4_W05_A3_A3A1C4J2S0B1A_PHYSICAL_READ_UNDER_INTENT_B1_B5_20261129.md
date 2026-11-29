# FARO V5 — W05-A3A1C4J2S0B1A · B1–B5, cinco SQLite SQL16 canónicos bajo INTENT

Fecha local 2026-11-29. Base exacta: `177fa0603bc42a0a79e1914d350cc617c00a48fe`. Unidad independiente `S4_W05_A3A1C4J2S0B1A_SQL16_PHYSICAL_READ_UNDER_INTENT_DEV`.

**PREAUDITORÍA B1–B5.** B6/B7 NOT_RUN hasta aprobación de guard y permiso READY individual exact4. Esta unidad solo prueba lectura física. **No publica recibo durable VERIFIED, no emite preSwitchAdmissionPort y no permite un cambio de puntero.** Su B7 no cerrará S0B global: después vendrá S0B1B con recibo VERIFIED y recuperación real.

## B1 — Dependencia verificada, código/CI original
- S0B0 B7 PASS scoped `INTENT_ONLY` en `docs/v5/FARO_S4_W05_A3_A3A1C4J2S0B0_WAL_INTENT_LEDGER_B7_PASS_XML8_20261129.md` blob `6128ebd94dcecb2a18a121cf60c967e348ce0f5f`; código `7c503e26cfcb233f4fb545b8f399de4af8f17f5a`, CI `46280939179` SUCCESS y XML original 8/8, artifact `15318277137`; guard `46280939198` SUCCESS. Cierre checkpoint `177fa0603bc42a0a79e1914d350cc617c00a48fe`, guard `46281287899` SUCCESS, writer RELEASED epoch2370, permiso anterior BLOCKED. No repetir.
- `FileSql16WalIntentLedger.kt` blob `3d98e12e0ed79fe399475f5d934bffa907548a24` garantiza root lease `finance9-dev-root.lock`, material gate, J1 original hash final, identidad operación + full pointer SQL15 + target SQL16 + fingerprint cinco main DB, SQL15 COMPLETED, journal SQL16 VALIDATED, no replay fence ni material WAL frames. Su estado único `INTENT_ONLY` es **necesario pero no suficiente** para admitir lectura física.
- `FaroV5GenerationStoreGraph.kt` reutiliza `requireStrictV2StoreSchemas` privada con `walAwareCandidate16=true` y `ActiveSqlitePreflight.requireAll` sobre cinco SQLite, pero su actual método `inspectSql16CandidateReadinessDevReadOnly` abre exclusivamente **scratch**, no original. C4J2R B7 5/5 ya cerrado; no reejecutar esa unidad.
- `RealityHousehold16KitchenRowsPort.captureCandidateWalAwareReadOnly` usa `BundledSQLiteDriver SQLITE_OPEN_READONLY|SQLITE_OPEN_NOFOLLOW` (sin `immutable=1`), valida versión 16, quick_check, 6 secciones Kitchen y los recibos COMMITTED. Método original no se modifica.
- S0A CI `46265674673`, XML 3/3 PASS, ya demostró sidecars reales sobre original canónico **en @TempDir**, sin alterar hashes main DB. El ticket J1 SEALED falla ante -wal/-shm originados por SQLite. S0B1A debe conservar INTENT durante todo el read sin transformar el ticket.

## B2 — Integración mínima / compatibilidad
- Reutilizar estrictamente `FileSql16WalIntentLedger`, `FileBootstrapJournal`, `FileActiveGenerationPointer`, `GenerationStoreFiles.WORKSPACE_V2`, `FileStorageGenerationLayout`, `FaroV5GenerationStoreGraph.requireStrictV2StoreSchemas`, `ActiveSqlitePreflight` y Kitchen `captureCandidateWalAwareReadOnly`.
- No copiar DB a scratch. Probar *exactamente* `stage16.directory` donde J1 las dejó SEALED. El ledger adquiere el root lock una sola vez y mantiene guardia material durante la lectura de las cinco DB. El origin SQL15 debe permanecer completo (sequence + generationId) antes, durante y después de cada sesión.
- El `FileSql16WalIntentLedger` no publicará VERIFIED en esta unidad; una nueva función scoped `observeCanonicalUnderIntent` sirve solo como ventana acotada de lectura bajo lease. Retorno tipado Kitchen snapshot es información, NO autoridad de cambio generacional.
- V4.4 solo inspira UX de Cocina, no almacenamiento. No tocar `main`, V2 productiva, apps ni permisos de pagos/stock.

## B3 — Alternativas y evidencia primaria
- https://sqlite.org/wal.html : read-only WAL puede requerir o crear -wal/-shm; no hay atomicidad garantizada entre 5 DB por SQLite.
- https://sqlite.org/uri.html : `immutable=1` no debe usarse para target potencialmente live; podría ignorar frames.
- https://sqlite.org/walformat.html : sidecars WAL y SHM tienen ciclo independiente; no borrar, no checkpoint manual ni inventar recuperación.
- A) Hacer lectura solo scratch: DESCARTADO; no prueba bytes/camino originales. B) Abrir fuera del root lease tras soltar el ledger: DESCARTADO; introduce TOCTOU y rompe pin de puntero. C) Ejecutar método privado de preflight sobre mismo target físico **dentro del callback acotado por ledger**: ELEGIDA. D) Escribir inmediatamente VERIFIED: DESCARTADA para esta subunidad: aún faltan pruebas de crash entre lecturas y recibo fase posterior.

## B4 — contrato exact4
**Rutas permitidas, y ninguna otra:**
1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16WalIntentLedger.kt` — sumar únicamente `observeCanonicalUnderIntent`: requiere intent preexistente inmutable, full pointer y J1 verificados; material gate + root lock vivos; entrega fence no opcional para comprobar durante read, rehace validación de main fingerprint y sidecars tras callback. No publica registro adicional ni devuelve derecho de switch. Si callback falla, propaga excepción y no toca journal/pointer.
2. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt` — sumar `inspectSql16CanonicalUnderWalIntentDevReadOnly` internal DEV: adquiere ledger; `prepareIntent` solo bajo stage SEALED o reanudación válida; luego `observeCanonicalUnderIntent` y `requireStrictV2StoreSchemas(canonical.dir,activeGeneration=false, planningStage8=true, financeStage9=true, auxiliary4=true, householdStage16=true, commercialEvidence2StagedDev=true, walAwareCandidate16=true)`. Finalmente Kitchen WAL-aware sobre **Reality original canónica**, sin `immutable=1`, y fence antes, entre y después. No nueva graph instance ni API PRODUCTIVA. No emite `GenerationPreSwitchAdmissionPort`.
3. `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16WalIntentPhysicalReadTest.kt` NUEVO — fixture real J1 proveniente de test histórico, @TempDir, pruebas físicas positivas/negativas y crash/restart; sin tocar fixture certificada de J1/S0B0.
4. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s0b1a-intent-physical-read.yml` NUEVO — guard padre READY exact4, CI JVM dirigida, XML original y contador exacto, artifact; no Android APK ni acciones financieras.

## B5 — matriz adversarial mínima antes de B7
- T01: lector **canónico**, no scratch, cinco DB con esquemas exactos 16/2/2/4/4, presencia de seis secciones Kitchen y receipts COMMITTED; hashes main iguales, sidecars WAL/SHM sólo regulares nlink1 y WAL <=32 bytes, sin rollback journal; SQL15 full pointer intacto; J1 journal VALIDATED; sólo un INTENT seq1.
- T02: crash inyectado tras iniciar ventana física, no durable VERIFIED; reintento idempotente bajo mismo ticket, sidecars vacíos; no borrar archivos del original.
- T03: propietario revocado durante callback, pointer cambiado (incluido ABA), lock ocupado, ticket cambiado, journal no VALIDATED: **STOP sin switch**.
- T04: symlink/hardlink sidecar, WAL con frames >32B, fallos SQLite/integrity/foreign keys, sustitución de target: **STOP**.
- T05: workflow preflight exact4, clase y tests compilan con Java21, original XML con conteo real, guard final SUCCESS. No asumir PASS hasta que exista.
- T06: ninguna escritura funcional de Cocina ni flujo de stock/pagos/Apply; V2 productiva y Auto/Noche OFF.
- S0B1B posterior: diseñar sólo tras PASS de S0B1A recibo durable VERIFIED físicamente atribuible al lector, crash entre 5 DB y fsync, rechazo de WAL externo, y fase de preSwitch. S1 switch/rollback independiente y bloqueado.

**B5 decisión:** APTO PARA PERMISO EXCLUSIVO exact4 de **lectura física bajo INTENT** tras guard documental SUCCESS. Cero autoridad para SQL16 ACTIVE y S1. B6/B7 NOT_RUN en este documento.
