# FARO V5 — W05-A3A1C4J0 · Atestación del ticket SQL15 COMPLETED para sucesor SQL16 (B1–B5)

Fecha local 2026-11-28. Rama `work/s3-night-20261102`; HEAD revisado `80ba8f8216506adefdcd1b73178343ffbc1d72d2`.
Estado: PREAUDITADO, **B6/B7 NO EJECUTADOS**. El READY NO está emitido por este documento.
Unidad exacta: `S4_W05_A3A1C4J0_SQL15_COMPLETED_PREDECESSOR_DEV`.
Este puente **no activa SQL16**, no crea ticket, no cambia journal/pointer, no autoriza Apply productivo ni sustituye la futura unidad C4J1.

## B1 — Evidencia real y brecha específica
- C3B2 B7 PASS 9/9 JVM, run 46207786723; C4P B7 PASS **2/2 original JUnit XML** run 46210262254 commit 9fa17df9dd03d0d12764ce9121a2bf9b02b5971d, artifact 15289467980; guard final del checkpoint 46210759891 SUCCESS; permiso C4P consumido BLOCKED y writer RELEASED época 2329.
- `FaroV5Household15Evidence2DevJournaledCutover.kt`, blob `88a48d0835e1a6a5288ff7958d946b68937cab47`: `hasCompletedSelection` verifica ticket SQL15, journal COMPLETED, fence RESTORE, puntero completo y `journal.pending().isEmpty()`. La operación SQL16 creará legítimamente un journal pendiente; por lo tanto, no se puede invocar este verificador sin perder la genealogía.
- El ticket SQL15 incluye origen, destino, source, hash del ciphertext V12, hashes de stores y SHA/operation de ticket previo SQL14; el parser actual de ticket SQL15 es privado. `readPriorEvidence` revalida SQL14 COMPLETED durante el propio cutover SQL15 pero no ofrece un testigo tipado de lectura para el siguiente cutover.
- `FaroV5Household15Evidence2DevJournaledCutoverTest.kt`, blob `2b39c3f429a62043141be9144e14e1a9cb881dd7`, certificó selección/rollback/recovery SQL15, no exposición segura de linaje SQL15 mientras existe un journal sucesor.
- B7 C4P comprobó que los Review/Apply COMMITTED de compra 10 / recepción 7 sobreviven a selección SQL15 auténtica y FBS2v13→SQL16 STAGED; **no** hubo cutover SQL16, Android/G15 ni pagos.

## B2 — Comparación con V4.4 y reutilización interna
V4.4 se mantiene READ_ONLY y es referencia únicamente UX; no copiar SQLite ni emisores de tickets. Reutilizar sin duplicar `readTicket` y chequeos SQL15, `FileBootstrapJournal`, `FileGenerationReplayFence`, `ActiveGenerationPointer`, `FileStorageGenerationLayout`, `ActiveSqlitePreflight` y verificación digest de ticket SQL14. Preservar `hasCompletedSelection` estricto para consumidores viejos, separando un puerto **interno read-only** de predecesor para un solo successor RESTORE. La IA prepara; FARO ejecuta.

## B3 — Investigación, alternativas, decisión falsable
- A: omitir `pending().isEmpty()` globalmente: **DESCARTAR**, abriría consumidores históricos a journals ajenos.
- B: copiar tickets, fabricar COMPLETE, borrar journal sucesor o fijar solo generationId: **DESCARTAR**, pierde autenticidad, ABA y recuperación.
- C: testigo interno exclusivo de SQL15 COMPLETED, atado al ticket original/hash, SQL14 previo, ROOT, journal/fence, puntero `sequence + 1/+2` coherente con fase exacta del successor, con negativa por operación ajena: **ADAPTAR**, sin dependencias nuevas.
- SQLite WAL `https://www.sqlite.org/wal.html`: referencia sobre consistencia/durabilidad; no aporta transacción multi-DB. Android offline first `https://developer.android.com/topic/architecture/data-layer/offline-first`: LOCAL_ONLY; no cloud.
- Hipótesis falsable: ante un successor PREPARING/VALIDATED, el testigo sigue reconociendo **el mismo SQL15 COMPLETED histórico**, pero no acepta ticket SQL15 ausente/corrupto, SQL14 reemplazado, journal ajeno, target falso o puntero con ABA.

## B4 — Diseño mínimo y rutas exactas (no READY aún)
1. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household15Evidence2DevJournaledCutover.kt`: nuevo retorno tipado `CompletedSql15PredecessorEvidence` y método interno read-only `attestCompletedPredecessorForSuccessor(root, selected15, successorOp)`. Debe comprobar ticket SQL15 SHA/estructura, SQL14 previo exacto, journal SQL15 COMPLETED con `materialWritesAccepted`, fence RESTORE instalado y MIGRATION ausente, esquema SQL15 real, y journal posterior **solo** del successor exacto. El puntero actual se coteja con la fase de esa operación (antes switch, después switch y rollback), sin habilitar escritores.
2. `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household15Evidence2DevJournaledCutoverTest.kt`: positivos reales en fixture de cutover SQL15 existente y negativos de ticket, fase/journal, puntero/ABA y previos. No representar el fixture sintético como COMMITTED host real; ese hecho corresponde a C4P.
3. `.github/workflows/faro-v5-s4-w05-a3a1c4j0-sql15-predecessor.yml`: JVM Java21 `:store:generation:test` dirigido a la clase existente, gradle variant sin Android; preflight del padre exact3, JUnit XML original, artifact sin inventar resultados. Ajustar la tarea Gradle real por evidencia de workflows anteriores **antes** de READY.

Prohibido tocar `FaroV5GenerationStoreGraph.kt`, C3B2, app hosts de compra/recepción, tests certificados A2E, `main`, V4.4, S2 y módulos W1/W2/W3; prohibido habilitar SQL16 ACTIVE, stock real, pagos, V2 productiva y Auto/Noche. No hay permisos globales, solo estas tres rutas.

## B5 — Auditoría adversarial y barreras
- J0-01: cortar SQL15 mediante `authorize/start` reales (no insertar ticket COMPLETED sintético); validar testigo con journal successor inexistente.
- J0-02: después de journal del successor en PREPARING y VALIDATED, `hasCompletedSelection` histórico sigue denegando global pending, pero testigo nuevo admite **solo** successor exacto.
- J0-03: journal ajeno pendiente → fail closed; journal successor con origen/target/RESTORE incongruente → fail closed.
- J0-04: pin ticket SQL15 alterado o eliminado, archivo SQL14 ausente/alterado, journal SQL15 no COMPLETED o sin fence → fail closed.
- J0-05: pointer con secuencia ABA/target ajeno o fase PRE-SWITCH con puntero cambiado → fail closed; recuperación post-switch/rollback requiere fase congruente.
- J0-06: viejo SQL15 `hasCompletedSelection` mantiene semántica intacta; no abre SQL16 ACTIVE ni crea nueva evidencia de Apply real.
- J0-07: CI de SHA exacto + XML original y guardian SUCCESS antes de B7; no afirmar Android API35, APK, G15 o SQL16 cutover.

Puertas de ejecución: publicar este doc con writer CAS→RELEASED; guard documental SUCCESS; nuevo permiso READY exact3 en commit documental propio con B1–B5 blob+markers, `last_code_review` PASS C4P; guard READY SUCCESS; preflight exact3; adquirir writer CAS; B6 rutas exact3/commit FARO-UNIT; release para CI; B7 PASS o RED_FIX solo por XML original. La siguiente `C4J1` (autoridad SQL16 ticket, journal y ACTIVE DEV) requiere **otra** revisión B1–B5/READY y no puede usar un READY de J0.
