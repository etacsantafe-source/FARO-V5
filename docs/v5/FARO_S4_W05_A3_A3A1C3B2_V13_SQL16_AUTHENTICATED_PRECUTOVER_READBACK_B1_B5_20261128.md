# FARO V5 — W05 A3A1C3B2 · pre-cutover autenticado V13 / SQL16 (B1–B5)

Fecha: 2026-11-28. Rama `work/s3-night-20261102`. Baseline HEAD `64289ce738c9c24e685aa3cf6012fb10a7547752`.
Unidad candidata: `S4_W05_A3A1C3B2_V13_SQL16_AUTHENTICATED_PRECUTOVER_READBACK_DEV`.
**Solo preauditoría documental B1–B5. No hay B6/B7 ni permiso READY en este commit.** El paso B6 es condicionado a guard documental SUCCESS, permiso exacto independiente y preflight. W05-A3A1C global sigue OPEN.

## B1 — Evidencia real y brecha exacta

1. El último código funcional certificado es `47d5ccad398ac66befeb623b610c9f8b2a137c54` (A3A1C3B1), B7 PASS en `docs/v5/FARO_S4_W05_A3_A3A1C3B1_B7_PASS_20261128.md` blob `15119f3f0c7ba29a3447fff2ba6e631d07431fae`, guard `46206037882` SUCCESS y CI `46206038000` SUCCESS con XML originales **33/33 JVM**. Checkpoint `64289ce738c9c24e685aa3cf6012fb10a7547752`, guard final `46206513976` SUCCESS, writer RELEASED época 2317 y permiso de B1 BLOCKED consumido. No repetir C0/C1/C2/C3A/C3B0/C3B1 ni A1/A2.
2. `FaroV5Household16V13StagedReplay.kt` blob `a246921c1ec0008e2acba8bd7e42aa3b2feb0630`: restore de V13 auténtico con pin de ciphertext original, mismo lease, origen/generación/secuencia, verificación de cinco stores por `observeForVerification(...stageSixteen=true)`, seis secciones Cocina mediante `captureTrustedSealedStageSixteen`, fingerprints de cinco DB y rechazo de stage parcial o divergente. Repara exclusivamente Cocina **vacía** desde V13 original en SQL16 STAGED; NO es readback independiente sin mutación.
3. `FaroV5Household15PreCutoverReadback.kt` blob `c05d0782222bc2be6fe82652d0765bd221d3cffd`: patrón READ_ONLY SQL15 ya existente, `EvidenceOnly`, `StagedSqlitePreflight.requireAll`, igualdad de cinco stores, pin y huellas de archivos. **No aceptar SQL16 haciéndolo pasar por SQL15**. `FaroV5Household16Fbs2Codec.kt` blob `0bccaad0936cad052535022180423eacd8ca1581` define `FaroV5Household16Fbs2Snapshot.matchesSource`, sección Kitchen validada y receipts COMMITTED del snapshot; la existencia de receipts en un fixture NO acredita un Apply del host.
4. `FaroV5Household13V10StagedReplay.kt` blob `d392a75e8678e0f48a401d89582fd2c386fef2b2`: `AuthenticatedHousehold13RestoreArchive.openV13Projection` conserva ciphertext original y brinda snapshot SQL16. `FaroV5GenerationStoreGraph.kt` blob `95b92e4695ea3cb3a8a607241fbb1c9c5f3e1466` y `FaroV5Household15Evidence2DevJournaledCutover.kt` blob `88a48d0835e1a6a5288ff7958d946b68937cab47` aún sólo acreditan admisiones/cutover anteriores a SQL16, no SQL16 ACTIVE ni ticket V13 auténtico.
5. Brecha de esta unidad: **un verificador pre-cutover V13→SQL16 estrictamente observacional e independiente de restore**, con evidencia tipada, identidad/fence/bytes preservados en toda inspección. No existe todavía selección SQL16, journal SQL16 de producción, apertura ACTIVE SQL16 ni origen Review/Apply COMMITTED real. Ninguno se simula.

**Criterio binario:** una copia SQL16 STAGED ya sellada y plenamente poblada, ligada al V13 original autenticado, puede leerse sin alterar ningún byte ni puntero; discrepancia, origen ambiguo o lease revocado ⇒ STOP. Este certificado es necesario pero **no suficiente** para C4.

## B2 — Comparación y reutilización sin regresiones

- V4.4 aporta UX conceptual de Cocina bajo SmartCompra, sin autoridad de SQLite/Apply que sea válida para la migración. No copiar V4.4 ni modificar `main`.
- Reusar en V5 el mismo `FileRestoreArchiveIdentity`, `FaroV5Household12PurchaseSql12Port.requireSealedStage`, `AuthenticatedHousehold13RestoreArchive.openV13Projection`, `FaroV5Household13V10StagedReplay.observeForVerification(...stageSixteen=true)`, `RealityHousehold16KitchenRowsPort.captureTrustedSealedStageSixteen`, los cinco stores, `MaterialWriteQuiescencePort` y el `PreparedPlanEnvelopeVerificationPort` existente.
- A diferencia del replay C3B1, la ruta B2 **no llama a restore**, no migra, no inserta Kitchen, no escribe ticket y no crea segundo owner o generación. A diferencia de SQL15, verifica versión **16** y seis secciones Kitchen además de los cinco stores. Debe preservar los contratos cerrados de A2E, C3B0 y C3B1.
- Restringir `planVerifier` al verificador real propagado; si Workspace contiene planes que no se pueden verificar, rechazar. Leer Evidence2 no autoriza tratarla como Reality.

## B3 — Investigación externa y elección justificada

Referencias primarias consultadas para riesgos: SQLite WAL (`https://www.sqlite.org/wal.html`) especifica que cambios en varios DB ATTACHed con WAL son atómicos **por DB**, no colectivamente; SQLite PRAGMA (`https://www.sqlite.org/pragma.html`) distingue `integrity_check` de `foreign_key_check`, y confirma durabilidad de `synchronous=FULL`. No usar `quick_check` o transacciones separadas como prueba de consistencia semántica entre cinco stores. Referencias de producto ya relevadas: `https://github.com/grocy/grocy` y `https://github.com/TomBursch/kitchenowl` — **solo REFERENCIA** de dominio Cocina, sin incorporar dependencias, código ni licencias.

Alternativa A: promover SQL16 por confiar en B1 replay 33/33 y un `PRAGMA integrity_check`: **DESCARTAR**; no prueba identidad V13 ni igualdad cross-owner ni ausencia de mutaciones durante lectura. Alternativa B: reutilizar `FaroV5Household15PreCutoverReadback` forzando `user_version=15`: **DESCARTAR**, rompe versión y puertas de Reality. Alternativa C: implementar una fina prueba `EvidenceOnly` SQL16 bajo lease, autenticando el V13 original y comparando cinco stores+Kitchen contra él con pin/fingerprints antes/después: **ADAPTAR** del patrón SQL15, sin librerías/servicios nuevos. Hipótesis falsable: alterar cualquier store, ciphertext, puntero o Cocina después del replay lleva a rechazo sin escritura; toda ejecución positiva preserva hashes de cinco DB y puntero ACTIVE.

## B4 — Contrato de ejecución, EXACT3 propuesto (no autorizado aún)

1. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household16PreCutoverReadback.kt` — **nuevo** verificador read-only; `EvidenceOnly(sourceGenerationId,stageGenerationId,authenticatedArchiveSha256)`; API interna `verifyOnly(operation,stage,origin,archive,passphrase)`. Debe exigir stage INACTIVE, `user_version=16`, cinco DB selladas, SQL16 Kitchen y `FileRestoreArchiveIdentity.requireExistingPinnedArchive` original antes y después. Bajo un único lease/fence, autenticar V13 mediante `openV13Projection` una vez, `matchesSource(origin)`, origen != target, capturar fingerprints pre/post de los cinco stores, `observeForVerification(...stageSixteen=true)` igual al V13 esperado y seis secciones Kitchen iguales. Revalidar pointer exacto y huella de ciphertext; no retornar `EvidenceOnly` si falla cualquiera de estas invariantes. No emitir ticket ni permitir cambios.
2. `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16PreCutoverReadbackTest.kt` — **nuevo** harness JVM de invariantes positivos/negativos; fixtures de receipts solo para probar la estructura interna, nunca como certificado de Apply real.
3. `.github/workflows/faro-v5-s4-w05-a3a1c3b2-v13-sql16-precutover-readback.yml` — **nuevo** CI dirigido Java21/Gradle/JVM con preflight del permiso del padre, prueba nueva, regresión C3B1/B0 cuando exista justificación y comprobación de conteos desde XML originales por SHA, 0 fallos/errores/skips y nombres de tests únicos. No preasignar PASS ni inventar cantidad.

Ninguna otra ruta funcional está incluida: especialmente NO tocar `FaroV5Household16V13StagedReplay.kt`, `FaroV5Household15PreCutoverReadback.kt`, `FaroV5GenerationStoreGraph.kt`, `RealityStore.kt`, `FileBootstrapJournal`, `FaroV5Household15Evidence2DevJournaledCutover.kt` o app/Android. Si código nuevo requiere otra ruta: **STOP**, delta B1–B5, guardia y permiso regenerado antes de B6. Queda prohibido SQL16 ACTIVE, cutover, stock/Apply real, pagos, V2 productiva, Auto/Noche y G15.

## B5 — Matriz adversarial y puertas

- T01: V13 auténtico original, fuente y cinco stores exactos, Cocina poblada SQL16; EvidenceOnly correcto, sin modificar bytes/puntero/archivo.
- T02: segundo readback con el mismo pin/lease da mismo resultado y fingerprints, sin restore ni reinsertar Kitchen.
- T03: V13 ciphertext alterado o reemplazado por otro ciphertext lógicamente equivalente ⇒ rechazar identidad original.
- T04: contraseña falsa, V12 en lugar de V13, source principal equivocado o manifiesto no canónico ⇒ STOP sin mutación.
- T05: sequence antigua, generación fuente == target, ABA de puntero y pin de otro operation/target ⇒ STOP.
- T06: SQL15 por lector16, SQL16 por lector15, versión/schema/trigger de Kitchen dañados ⇒ STOP, no degradar versión.
- T07: Cocina parcial/divergente, receipt no COMMITTED, enlace de consumo inválido ⇒ STOP; no restaurar en fase read-only.
- T08: Finance9, stock, Needs o ledger mutado con Cocina igual ⇒ STOP por cinco stores.
- T09: Workspace, Auxiliary, Web/Evidence2 divergentes con Reality igual; planes Workspace sin planVerifier válido ⇒ STOP.
- T10: WAL/SHM/journal externo, symlink/hardlink/alias del target, otro host o ACTIVE target ⇒ STOP antes de lectura aceptada.
- T11: revocación lease/host y mutación concurrente de archivo o puntero entre captura y cierre ⇒ STOP.
- T12: conservar tickets y journals previos, ACTIVE SQL15 intacta, cero SQL16 ticket nuevo, cero transacciones/mutación/Apply; no convertir fixture COMMITTED sintético en prueba de origen real.
- T13: sólo un verdadero Review/Apply COMMITTED del host, comprobado posteriormente, podrá desbloquear C4. Un `EvidenceOnly` exitoso de B2 **no** habilita journal ni cutover.

**Puerta**: commit documental B1–B5 → guard documental SUCCESS SHA exacto → emitir `READY` sólo para `S4_W05_A3A1C3B2_V13_SQL16_AUTHENTICATED_PRECUTOVER_READBACK_DEV`, exact3, cinco blobs/markers y `last_code_review` conservado de C3B1 B7; nueva guard SUCCESS → preflight real exact3 → writer CAS → código B6 con `FARO-UNIT:` propio y sin mezclar control → release → CI JVM XML originales y guard por mismo SHA → B7 independiente + permiso BLOCKED → checkpoint + writer RELEASED.

**Sweep posterior adelantable**: preparar la auditoría documental delta de C4 sobre readback, ticket y journal SQL16, pero **NO emitir C4 READY** mientras B2 no tenga B7 PASS y mientras no exista evidencia de procedencia real de Apply; no inferirlo de fixtures. A3A2/A3B y A3D siguen pendientes. V2 productiva, pagos, stock real, Auto/Noche, SQL16 ACTIVE y cutover OFF.
