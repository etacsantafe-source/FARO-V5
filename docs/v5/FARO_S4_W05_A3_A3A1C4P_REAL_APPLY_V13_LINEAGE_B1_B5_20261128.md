# FARO V5 — W05-A3A1C4P · Proveniencia genuina SQL15→FBS2v13→SQL16 STAGED, B1–B5

Fecha 2026-11-28; HEAD fuente 7852dc2b033fbaa4479aff5805aab9f4ab1960dc. Rama work/s3-night-20261102.
Estado PREAUDITADO DOCUMENTAL, B6/B7 NOT_RUN. Esta unidad NO autoriza SQL16 ACTIVE, ticket ni cutover.
Unidad C4P: S4_W05_A3A1C4P_REAL_COMMITTED_V13_SQL16_STAGED_LINEAGE_DEV.

## B1 — Evidencia específica y brecha

C3B2 B7 PASS SQL16 readback original, CI 46207786723 9/9, final guard 46208238492 SUCCESS, writer RELEASED epoch2323. S4W05InventoryGlobalDevAcceptanceTest.kt blob 1821d714c95713c9e1e1b8f875796c940791b61b tiene 1 @Test. Prepara un SQL12 EMPTY, luego purchase10 y receive7 reales por hosts de Review/Apply y recibe ReviewedConversationApplyResult.Committed. Captura dos Workspace planReviews COMMITTED con IDs reales, conserva recibos de inventario y ejecuta cutover journaled auténtico SQL12→SQL15. Tras SQL15 hay reserva, consumo, Undo y UI stock en la misma suite. C3B1 hizo restore V13→SQL16 sobre fixtures de COMMITTED sintéticos; C3B2 9/9 garantiza readback de stage, pero no enlaza la procedencia de C3B1 con host real. El delta debe verificar ese vínculo y no presentar snapshot reconstructed como Apply.

## B2 — Comparar y reutilizar

Reutilizar el setup de compra/recepción seleccionado, canonical plan verifier, FileStorageGenerationLayout, FileActiveGenerationPointer, FAROBAK2, FaroV5Household16Fbs2Snapshot con snapshot.base V12 y Kitchen validada, FaroV5Household16V13StagedReplay y FaroV5Household16PreCutoverReadback. Conservar sourceGenerationId/sequence full-pinned y contenido Workspace y Reality genuino. V4.4 solo inspira UX, no su base de datos. No implementar un segundo owner, ni lógica de stock productivo o Apply nuevo.

## B3 — Alternativas externas y decisión

SQLite WAL https://www.sqlite.org/wal.html explica por qué el snapshot entre cinco DB requiere owner cerrado/fence y no un COMMIT multi-DB general; https://www.sqlite.org/backup.html evita copiar DB abierta sin garantía de coherencia; https://www.sqlite.org/pragma.html prueba que quick_check no confirma procedencia. A) Reusar fixtures C3B1 y declarar Review/Apply real: DESCARTAR. B) Modificar C3B2 para autorizar SQL16 ACTIVE: DESCARTAR, no es lectura. C) Añadir una prueba a la suite app ya certificada y CI exacta propia: ADAPTAR. Sin nuevas dependencias, sin APIs pagas y sin código de V4.4.

## B4 — Contrato exact2, solo test y workflow

Ruta 1: v5/app/src/test/kotlin/ar/com/faro/v5/app/S4W05InventoryGlobalDevAcceptanceTest.kt (existente). Agregar caso nuevo que use, por ruta comprobable, una generación SQL15 genuinamente seleccionada con ticket/journal COMPLETED, que procede de compra10/recepción7 Apply COMMITTED de host real; producir snapshot V13 original de esa generación sin reemplazar semántica histórica ni inserts sintéticos; stage SQL16 sin selección; usar restoreAuthenticatedV13 y verifyOnly del mismo ciphertext original bajo planVerifier canónico; comprobar los receipts Workspace y las cantidades 10,7,3 y cinco stores intactos durante el readback. Se admite Kitchen vacía si es lo único realmente confirmado, pero no fabricar Kitchen COMMITTED para superar el codec. Si el modelo de snapshot no permite conservar procedencia real con las APIs actuales, STOP, documentar la brecha y proponer puerto específico con nueva preauditoría: jamás romper alcance test-only.

Ruta 2: .github/workflows/faro-v5-s4-w05-a3a1c4p-real-apply-v13-lineage.yml (nueva). Java21, Android SDK, Gradle :app:test dirigido S4W05InventoryGlobalDevAcceptanceTest, preflight exact2 del permiso del padre y verificador de XML originales: conteo esperado según casos añadidos (1 existente + N nuevos real), 0 fallos/errores/skips, nombres únicos. Artifact XML original y guard de protocolo por SHA exacto. NO inventar que compiló ni predeterminar PASS.

## B5 — Adversariales y condiciones de aceptación

P01 fuente SQL12 realmente vacía antes de operaciones, purchase10 y receive7 devuelven Committed y no inserts manuales; P02 histórico Workspace captura exactamente dos plans COMMITTED correlacionados con receipts Reality; P03 selección SQL15 previa auténtica y pointer exacto; P04 creación V13 enlazada a esa fuente SQL15 y archivo ciphertext original, sin reseal intermedio ni pin sustituido; P05 stage SQL16 INACTIVE, readback igual a V13 para cinco stores y Kitchen y bytes idénticos al cerrar; P06 principal incorrecto, source ABA, versión V12 en lugar de V13, archivo resellado, pin errado o planVerifier ausente no pueden generar certificado; P07 conserva SQL15 seleccionado y no crea SQL16 ticket, journal ni selección; P08 estados sintéticos del fixture no cuentan como Apply real y nunca habilitan el C4J; P09 efectos en G15, Android API35 y seguridad productiva NOT_RUN; P10 si código Kotlin de app no puede acceder a snapshot internal de generation, publicar bloqueo/delta, no ampliar rutas furtivamente.

Puerta: publicar doc → guard documental SUCCESS → READY exclusivo de esta unidad, dos rutas exactas, B1–B5 con blob+markers, conservar last_code_review C3B2 PASS → guard READY SUCCESS → preflight real → writer CAS → commit B6 solo exact2 → release → CI XML originales → B7 PASS o RED_FIX → permiso consumido. C4J sin READY ni código en esta unidad. Mantener V2 productiva, pagos, stock real, Auto/Noche, Internet pago, SQL16 ACTIVE y cutover OFF. Main, V4.4, S2 y A1/A2 no tocados.
