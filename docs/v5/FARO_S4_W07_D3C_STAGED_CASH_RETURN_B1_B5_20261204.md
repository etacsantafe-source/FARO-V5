# W07-D3C · Devolución íntegra confirmada en copia aislada · B1–B5 diferencial
Base 6d291da2dba0bfb9d9a212b93a75e5ded8835809. Reusar contratos A/B+C/D1/D2/D3A y crédito D3B, sin activar stock, pagos, ni selección productiva del stage.

## B1
P07 PX16, D02/03/06/08/10/11: devolución sólo con hecho local auténtico de Finance, recibo previo y dos autoridades; no borrar historia. Hoy el lector W06 reconoce nodos purchase/expense, también presentes en W07: llamar Undo histórico sin criterio W07 podría omitir devolución efectiva o acreditación previa. La copia autenticada y v17 de W06 ya tienen los dos ledgers Undo append-only y un receipt, no se instala una migración en originales.

## B2
Reutilizar D1 ReturnFact, W06 restore FBS2 y SQLite v17, origin/Review/owner grants/Apply/recibo y proyección de W06. V4.4 sólo referencia en reversión trazable, no permisos ni rama. La acreditación D3B usa ID de compra/recibo estable, conservado como asiento real en snapshot. No reinterpretar una deuda de D2 ni devolución parcial como return cash; no tocar stock recibido.

## B3
SQLite upstream https://sqlite.org/lang_transaction.html y https://sqlite.org/wal.html, dominio público https://sqlite.org/copyright.html. Una sola transacción en la copia demostrada; no editar ni sustituir originales, ni tratar dos bases/copias como distribución atómica. Rechazar Undo original genérico para un source W07, ingreso previo, monto parcial o estado desconocido. Identidad de acreditación derivada del recibo de origen e inspeccionada en SQLite bajo la misma transacción que los dos efectos Undo.

## B4
Modo W07 Return sólo dentro de la copia de cinco archivos seleccionada por la custodia W06; origen exacto con sello W07, recibo y pago. Hecho de devolución íntegra desde el owner Finance independiente, ligada a ámbito de D1 y presente al aprobar y revalidar; ausencia de crédito exige lectura vigente del owner Finance y contraste de identidad real dentro del mismo ledger; el snapshot no valora por sí solo el estado ajeno. La evidencia es scoped a esa copia, no se publica como reversa en otro root. Incluir prueba de hecho e identidad en Review y volver a adquirir ambas autoridades a último momento. Se agregan void comercial y compensación Finance con un receipt/dedupe sobre el original, no se toca original ni se registran efectos externos. El modo W06 no accede a este camino. Observación de un COMMITTED sólo con plan, receipt y ambas filas físicas, sin nuevo Apply. Si el snapshot contiene un crédito previo o ya llegó stock, rechazar; si existe compensación posterior a snapshot no verificada (copia aislada), no autoriza reconciliar a producción.
Rutas literales:
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06DevUndoOriginReader.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06DevUndoReview.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06DevUndoTransaction.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06DevUndoReviewedHost.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06DevUndoAuthenticatedSession.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW07CashReturn.kt
- v5/store/reality/src/test/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16AtomicCoreTest.kt
- .github/workflows/faro-v5-w07-staged-return.yml

## B5
GO acotado a retorno íntegro cash DEV sobre copia v17 con lease/five-store pin: reversión dual y un receipt, ocultamiento/ausencia de retorno y crédito previo fallan cerrados, pérdida tarde del hecho revierte ambos, original idéntico, idempotencia y regresión W06 sin sello. Retorno parcial, financiado, con crédito previo y mutación del origen quedan fuera. CI dirigida y XML original; E integral todavía pendiente.
