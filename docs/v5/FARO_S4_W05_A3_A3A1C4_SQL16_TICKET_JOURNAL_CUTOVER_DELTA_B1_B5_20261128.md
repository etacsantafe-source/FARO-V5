# FARO V5 — A3A1C4 · Delta de selección SQL16 journaled DEV, B1–B5 documental

Rama: work/s3-night-20261102. Baseline: 7852dc2b033fbaa4479aff5805aab9f4ab1960dc. Fecha local: 2026-11-28.
ESTADO: DISEÑO Y AUDITORÍA DOCUMENTAL. A3A1C sigue OPEN. NO hay B6/B7 para C4, NO SQL16 ACTIVE, NO cutover.
Decisión: C4P (probar genealogía genuina del Apply hacia V13 en stage SQL16 sin seleccionar) → C4J (autoridad ticket/journal/recuperación SQL16, permiso propio posterior). No autorizar C4J antes de C4P B7 PASS.

## B1 — Evidencia verificable de HEAD y brecha

1. C3B2 B7 PASS scoped, código final 7faae8fdcf1305c17185a666b30aa3d2b59a80a9; CI 46207786723 SUCCESS, XML original 9/9 PASS, guard 46207786769 SUCCESS; checkpoint 7852dc2b033fbaa4479aff5805aab9f4ab1960dc y guard 46208238492 SUCCESS; writer RELEASED época 2323 y permiso C3B2 BLOCKED. C3B2 tiene EvidenceOnly SQL16 STAGED autenticado, no ticket, no selección.
2. C3B1 B7 PASS 33/33: FaroV5Household16V13StagedReplay.kt blob a246921c1ec0008e2acba8bd7e42aa3b2feb0630 implementa restore del ciphertext original V13 a SQL16 STAGED, reutilizando histórico SQL15. C3B0 23/23 y C3A ya cerrados; no repetir.
3. FaroV5Household15Evidence2DevJournaledCutover.kt blob 88a48d0835e1a6a5288ff7958d946b68937cab47: ticket de selección SQL15 con operation, pointer completo source/target, hashes de archivo/origen/destino, hash+operation de ticket SQL14 anterior; FileBootstrapJournal, FileGenerationReplayFence, GenerationSwitchCoordinator, recover() idempotente, foreground y lease exclusivos, checkCompleted. OJO: hasCompletedSelection requiere journal.pending vacío y ya no puede invocarse sin más mientras un nuevo journal C4 VALIDATED esté pendiente; el parser del ticket SQL15 es privado.
4. S4W05InventoryGlobalDevAcceptanceTest.kt blob 1821d714c95713c9e1e1b8f875796c940791b61b: compra de 10 y recepción de 7 por S4W05ManualPurchaseDevApplyHost y S4W05StockReceiveDevApplyHost, con ReviewedConversationApplyResult.Committed reales; dos planReviews COMMITTED con transactionId y receiptId en Workspace; selecciones journaled SQL12→13→14→15 verdaderas, luego reserva, consumo, Undo y stock UI. Es el eslabón real existente; NO equivale todavía a un FBS2v13 original de esa misma generación SQL15.
5. FaroV5Household16Fbs2Codec.kt blob 0bccaad0936cad052535022180423eacd8ca1581 valida seis secciones Kitchen y relaciones con receipts COMMITTED del snapshot; NO demuestra que esos receipts procedan de un host real. FaroV5GenerationStoreGraph.kt blob 95b92e4695ea3cb3a8a607241fbb1c9c5f3e1466 abre SQL16 SEALED inactivo, NO SQL16 ACTIVE.

Brecha binaria: demostrar una cadena genuina SQL15 ACTIVE seleccionado con Apply real y archivo V13 autenticado hasta SQL16 STAGED; después, bajo unidad separada, validar selección/rollback SQL16 con ticket previo SQL15 real, journal y read host sin permisos de escritura de stock ni Cocina.

## B2 — V4.4 y V5: reutilización sin duplicación

V4.4 solo UX Cocina dentro de SmartCompra, no copiar su SQLite. Conservar FARO V5 único writer, Kernel Apply/Review/receipts, cinco stores, Evidence separada de Reality, materialWriteGate, full pointer sequence, planVerifier real, FBS2v13 original, Stage16 readback C3B2, FileBootstrapJournal y GenerationSwitchCoordinator. Los snapshots de fixtures sintéticos no pueden sustituir el Review/Apply del test de app. El inventario confirmado es Household; Finanzas no recibe pagos ni stock.

## B3 — Investigación técnica y elección

Fuente primaria SQLite https://www.sqlite.org/wal.html: con WAL, cambios sobre varios ATTACHed DB son atómicos por DB, no como conjunto; NO usar una falsa transacción SQL multi-archivo para el cutover de cinco stores. https://www.sqlite.org/pragma.html: integrity_check y synchronous FULL no prueban igualdad semántica del historial Workspace/Finance9/Needs/Cocina. https://www.sqlite.org/backup.html: no copiar ficheros SQLite vivos por fuera de una captura coherente. Android Room WAL https://developer.android.com/reference/androidx/room/RoomDatabase.JournalMode se usa solo como referencia técnica, no dependencia.
Alternativa A: activar SQL16 porque C3B2 terminó 9/9 → DESCARTAR, carece de ticket/journal. B: portar cutover15 cambiando número de versión y fabricar COMMITTED → DESCARTAR, rompe autenticidad y puertas. C: primero una prueba C4P de linaje real sin selección; después C4J con ticket/journal y read host independientes → ADAPTAR, mínima ampliación de autoridad. D: introducir servicios externos o nuevo backend multiDB → DESCARTAR, aumenta complejidad, coste/egress y no resuelve CAS. Grocy/KitchenOwl de P04 siguen solo referencia de experiencia Cocina, no motor SQL.

Hipótesis falsable: exactamente los dos receipts reales de compra/recepción y sus Workspace planReviews sobreviven a FBS2v13 original de SQL15 seleccionado, replay STAGED SQL16 y readback exacto, sin cambio de pointer. Una igualdad de cifras 10/7 fabricada con inserts manuales NO satisface la hipótesis.

## B4 — Puertas individuales y rutas

C4P: solo añadir un test de aplicación al caso real y un workflow dirigido; se documenta por separado en docs/v5/FARO_S4_W05_A3_A3A1C4P_REAL_APPLY_V13_LINEAGE_B1_B5_20261128.md. C4P jamás modifica código de producción ni crea ticket SQL16. Rutas exact2 propuestas:
- v5/app/src/test/kotlin/ar/com/faro/v5/app/S4W05InventoryGlobalDevAcceptanceTest.kt
- .github/workflows/faro-v5-s4-w05-a3a1c4p-real-apply-v13-lineage.yml

C4J: CANDIDATO, no READY todavía: FaroV5Household16Evidence2DevJournaledCutover.kt (nuevo), FaroV5GenerationStoreGraph.kt (solo admisión ACTIVE SQL16 read-only), FaroV5Household16KitchenCutoverTest.kt, workflow dirigido y quizá puente tipado read-only de ticket SQL15 (FaroV5Household15Evidence2DevJournaledCutover.kt) si la auditoría lo requiere. Congelar rutas definitivas sobre HEAD vivo tras C4P B7 antes de cualquier B6 C4J. No alterar C3B2 para obtener ACTIVE. C4J debe revalidar ticket previo SQL15 auténtico incluso con su propio journal pending, sin aceptar operación ajena; necesita hashes original V13 y cinco stores, root lease, foreground, pointer CAS, recovery y rollback; nueva apertura de solo lectura para generaciones SQL16 seleccionadas, nunca stock writable por defecto.

## B5 — Matriz adversarial y criterios de STOP

C4P: T01 SQL12 compra10 y recepción7 por hosts reales, más dos COMMITTED Workspace identificables; T02 selección real SQL13→14→15 con ticket y journal COMPLETED; T03 V13 original derivado de SQL15 seleccionado con sourceGenerationId y sequence coherentes; T04 replay SQL16 STAGED + EvidenceOnly preservando cinco DB; T05 fixture synthetic COMMITTED no puede reemplazar recibos host; T06 source ABA, counterfeit ciphertext equivalente, planes sin planVerifier, file sidecar o lease revocado deben fallar; T07 ningún SQL16 ticket, journal, pointer cambiado, stock/cocina Apply o pago; T08 rechazar metadatos sin origen verificable.
C4J: T01 ticket SQL15 alterado o ausente STOP; T02 nuevo journal C4 no invalida pruebas del ticket previo exacto ni permite otra operación pendiente; T03 crash entre PREPARING, STAGED, VALIDATED, SWITCH_PREPARED, SWITCHED, HEALTH_VERIFIED y COMPLETED; T04 recuperación idempotente y rollback sin doble commit; T05 ABA/revocación/UNKNOWN fail closed; T06 cinco stores, Finance9, Workspace, Auxiliary, Evidence2, Kitchen y pin intactos; T07 lector SQL15 antiguo rechaza SQL16; T08 read host SQL16 no admite escritura ni acceso no autorizado; T09 prueba App real no es sinónimo de G15 ni producción. No declarar PASS de ninguna prueba no ejecutada.

PUERTA: C4P B1–B5 verificados → guard documental SUCCESS → READY nuevo exact2 solo C4P → preflight exact2 → B6 app JVM → CI XML original → B7 → C4J B1–B5 delta/READY propio. No SQL16 ACTIVE, no cutover, V2 productiva, stock real, pagos, Auto/Noche e Internet pago OFF. G15 NOT_RUN. main/V4.4/S2 y A1/A2 intactos.
