# FARO V5 — A3A1C4J1 · SQL16 ticket + journal PREPARED/VALIDATED, sin selección ACTIVE (B1–B5)

Fecha local 2026-11-28; HEAD de estudio 7679ff689670dc70f6232ca398e5401038ea1586; rama work/s3-night-20261102.
ESTADO **SOLO PREAUDITORÍA B1–B5**, SIN READY, SIN B6/B7. Prohibido activar SQL16, mutar el puntero o afirmar cierre global. Dependencia estricta: **C4J0 B7 PASS verificado**, que al momento de este documento está **WAIT_CI** (run 46211272013). C4J1 no hereda el permiso C4J0. No iniciar ninguna tarea automática.

## B1 — Evidencia real de origen / brecha
1. C3B2 B7 PASS: original V13 a SQL16 SEALED/INACTIVE con readback, JVM 9/9 run 46207786723.
2. C4P B7 PASS: compra10 y recepción7 COMMITTED de hosts DEV verdaderos, SQL15 COMPLETED real, FBS2v13, stage SQL16 sin selección, JVM 2/2 run 46210262254 y guard 46210759891.
3. C4J0 código actual `FaroV5Household15Evidence2DevJournaledCutover.kt` commit 7679ff689670dc70f6232ca398e5401038ea1586 agregó testigo tipado de SQL15 COMPLETED para futuro journal sucesor; **NO B7 PASS aún**. Guardia de protocolo 46211271939 SUCCESS. La CI 46211272013 estaba en ejecución al documentar; no inferir resultado.
4. `FaroV5Household16PreCutoverReadback.kt` blob b9986f8cfe4c84b7c9cc9f64f6a0f00c811f4450 verifica encrypted original/pin, cinco stores, Kitchen y NO cambia puntero, sin emitir ticket.
5. `FaroV5Household15Evidence2DevJournaledCutover.kt` antes de J0 (blob 88a48d0835e1a6a5288ff7958d946b68937cab47) muestra archivo ticket digestado con origen/destino/archivo y ticket anterior, publicación atómica fsync, journal PREPARING→STAGED→VALIDATED, y luego start/recover. No copiar por simple reemplazo 15→16: J1 sólo preparación y no admite start.
6. Brecha: hoy C4P puede demostrar source genuina, restore y readback SQL16 en STAGED, pero no existe ticket/journal SQL16 durable validado. Un `execution_receipt` sintético no puede reemplazar C4P ni C4J0.

## B2 — Reutilización y frontera V4.4
V4.4 permanece READ_ONLY, sólo referencia de experiencia UX. Reutilizar `FileStorageGenerationLayout`, `FileActiveGenerationPointer`, `FileBootstrapJournal`, `FileGenerationReplayFence`, `FileRestoreArchiveIdentity`, gate material + root lease + `FaroV5Household16PreCutoverReadback`, `FaroV5Household15Evidence2DevJournaledCutover.attestCompletedPredecessorForSuccessor` **si y solo si C4J0 B7 PASS**. Owner único, Evidence distinta de Reality, verificador canónico de planes. No duplicar contratos ni reimplementar compras/recepciones.

## B3 — Alternativas y decisión técnica
- A: construir ticket desde stage SQL16 ya verificado sin procedencia SQL15 → DESCARTAR, omite ticket previo y Apply COMMITTED.
- B: crear ticket y activar en el mismo paso sin B7 independiente → DESCARTAR, dificulta adjudicar fallos de prepared journal y recovery.
- C: ticket SQL16 nuevo bajo lease exclusivo, atado a op/source full pointer, ciphertext original SHA256, destino SQL16 SEALED, hashes de stores, SHA ticket SQL15 anterior y su operation COMPLETED, conservando ante reintentos el MISMO ticket y la MISMA archive; journal validated idempotente, puntero sin cambios → ADAPTAR para J1.
- D: SQLite ATTACH/transaction global WAL → DESCARTAR para atomicidad multi DB (`https://www.sqlite.org/wal.html`); no nuevo backend ni API pagada. Publicación durable ticket con `ATOMIC_MOVE`, `FileChannel.force`, parent fsync según patrones V5.
Hipótesis: SQL15 REAL COMPLETED + original ciphertext V13 + SQL16 STAGED autenticado y sellado permiten EXACTAMENTE una autorización DEV de journal VALIDATED, sin cambiar ACTIVE ni aceptar escrituras Cocina.

## B4 — Contrato y rutas candidatas exactas, no permiso
Proponer nueva unidad `S4_W05_A3A1C4J1_SQL16_TICKET_VALIDATED_ONLY_DEV`:
1. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household16Evidence2DevJournaledCutover.kt` **nuevo**. Solo `acquire`, `authorize`, `inspectPrepared` y `close`. **No `start`, `recover` con selección, switch, cutover ni Apply** en J1. Ticket SQL16 versionado y SHA digest original inmutable; ticket SQL15 previo con hash y operación, journal RESTORE PREPARING/STAGED/VALIDATED; contrato fail closed si hay otra operación pending, pointer no coincide o falta host cerrado+foreground.
2. `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16TicketJournalPrepareTest.kt` **nuevo**; tests de journal durable antes/después restart con SELECTED SQL15 real, sin insertar COMPLETED falso. Se puede reutilizar fixture test SQL15 con selección real, y C4P sólo como evidencia del host real si no es posible reproducirlo en el módulo generation.
3. `.github/workflows/faro-v5-s4-w05-a3a1c4j1-sql16-ticket-validated.yml` **nuevo**: preflight padre READY exact3, Java21, Gradle `:store:generation:test` dirigido, XML JUnit original con casos exactos, artifact SHA/guard. NO agregar rutas furtivas.

Si falta un puerto de ticket SQL15, si `C4J0` falla o si no se puede probar el pin original sin crear un segundo cifrado, **STOP** y publicar nuevo delta B1–B5 antes del siguiente READY. No agrandar permiso para incluir Graph/RealityStore para esta fase. La futura **C4J2** será aparte: `GenerationSwitchCoordinator`, `recover/rollback`, apertura SQL16 ACTIVE read-only con ACL y full-pointer, ensayos crash/ABA, CI exacta y permisos propios. No mezclar J1 y J2.

## B5 — Adversariales de aceptación J1
- J1-T01: SQL15 fuente seleccionada con ticket/journal COMMITTED originales, C4J0 PASS; autorizar sin previa selección devuelve STOP.
- J1-T02: contraseña errónea, ciphertext corrompido o resellado con igual payload y distinto pin, target SQL16 con diferencia Reality/Finance9/Workspace/aux/evidence/Kitchen o sidecar → STOP sin ticket.
- J1-T03: ticket SQL15 previo alterado o ausente, operación previa distinta, viejo pointer ABA o ajeno pending → STOP.
- J1-T04: foreground denegado antes/después readback, host abierto, lease ocupado, planVerifier ausente o inválido → STOP y sin journal validado.
- J1-T05: crash después de ticket, PREPARING o STAGED y replay exacto → revalidar y avanzar a VALIDATED sólo contra bytes originales; rehacer con otro ciphertext/reseal → STOP.
- J1-T06: journal de operación ajena, ticket reemplazado, target distinto, permisos de archivo/symlink/hardlink → STOP.
- J1-T07: dos autorizaciones mismas identidad y bytes → resultado idempotente; ningún segundo journal/Apply, ninguna escritura SQL15/SQL16 de datos, ningún cambio de puntero; abortar no significa cambiar ACTIVE.
- J1-T08: durante/tras J1 el ticket SQL16 aún **no** certifica COMPLETED/ACTIVE; `FaroV5GenerationStoreGraph` rechaza SQL16 ACTIVE, V2 productiva/pagos/stock real/Auto/Noche OFF.

### Puertas
C4J0 B7 PASS + guard final y writer RELEASED → revalidar este doc contra HEAD, corregir delta si difiere → guard documental SUCCESS → permiso READY exact3 **nuevo**, separado y anterior a cualquier B6 → preflight exacto + writer CAS → commit con FARO-UNIT, liberar writer → CI/XML original + guard → B7 PASS/RED_FIX. **NO** emisión de READY/ACTIVE en este checkpoint documental ni SQL16 cutover. No tocar `main`, V4.4, S2, A1/A2, ni código certificado C3B1/C3B2/C4P.
