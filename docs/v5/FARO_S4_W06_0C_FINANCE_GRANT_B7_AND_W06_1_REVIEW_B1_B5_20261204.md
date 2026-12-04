# FARO V5 · W06-0C B7 y diferencial W06-1

## B7 — W06-0C PASS acotado, 5/5
Código e3492b260b703b10f7f21a70c283c6ea955c1673; guardia 47314042526 SUCCESS. B1–B5 2b52d3c6d0d7f70de8fb7ee87ce61b428b5773fd, guardia 47313626960 SUCCESS; READY exact3 4ad80a400f6403685b879ac0bd7d4fec83c07fcb, guardia 47313762809 SUCCESS. CI dirigida 47314042663, job 144976390289 SUCCESS; artifact original 15829044646, HEAD exacto, ZIP SHA256 4b928250ebb46c19159f1d56aa9c9d51600159319d300d78efbbc233374f6d86, XML SHA256 ae0f1ec5f231fa3a78d1416d3ef7b354dbc9282f84850fa1f42077ad7521a436. Cinco casos, cero fallos, errores u omitidos, descargados y verificados de forma independiente.

Derivación limitada a política Finance existente y vigente de la generación exacta. Permiso sólo se consume para el COMMITTED y receipt exactos, una vez. Revocación y cambio de epoch bloquean la operación. Los tests usan fault injection en la misma transacción; no demuestran revocación entre procesos ni que el host de dos owners ya esté montado. No repetir W06-0B. Sin Android, pagos ni stock real. W06 no tiene B7 global.

## B1 — W06-1, delta contra el cierre W06-0C
Se preserva W06-0B físico. Preparar parte canónica antes de montar el host: `PreparedPlan.of` y `PreparedPlanEnvelopeCodec` existentes. HouseholdManualPurchaseReview no incluye precio/cuenta/moneda, FinanceEntryRecordPayload no incluye moneda y el binding consulta la cuenta viva. PlanFingerprinter sí incluye el valor de cada dependency stamp. No tomar un approval, un capability ID, un token UI ni un sello de Evidence como permiso de escritura.

## B2
Reutilizar N-036 Household y N-025 Finance (no agregar catálogo ni copiar V4.4), verificando operation ID, executor, capability, BINDABLE, REALITY_MUTATION y descriptor actual exacto. Reutilizar patrón doble lectura Workspace de W00 sólo como validación canónica, no como autorización ni para dar acceso a operaciones W00.

## B3
GO para componer/verificar intención, no para autorizar efectos. Precio/cantidad/unidad del lado Household y cuenta/moneda/importe del lado Finance son entradas independientes del futuro host confiable; validar principal+generationId/sequence, especie EXPENSE, importe menor entero positivo e igualdad de moneda/importe; no conciliación automática. Cada dato que no figure en payload se incorpora mediante stamps ordenados de ambos owners, junto a revisiones. Clave de negocio compartida W06 = hash de principal, generación y purchaseRef (no conversación, nonce UI ni importe mutable); derivar IDs de nodo y asiento del mismo intent. Una revisión distinta para la misma compra genera fingerprint distinto, nunca una segunda identidad de negocio. No exponer ninguna mutación; mantener merge de autoridad prohibido.

## B4
Unidad S4_W06_1_CANONICAL_PURCHASE_EXPENSE_REVIEW_DEV, exact3:
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevW06CanonicalReview.kt
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevW06CanonicalReviewTest.kt
- .github/workflows/faro-v5-w06-canonical-review.yml

Entrada inmutable validada, plan de exactamente dos nodos en topología compra→gasto, verificación de un envelope canónico contra la intención y snapshots actuales. La implementación de esta unidad deliberadamente no abre Workspace ni Reality; la integración W06-2 debe tomar el mismo intent para ambos puntos de entrada, usar compare-and-set de Workspace y validar los stamps nuevamente donde se escribe. No informar aceptación de Review persistida ni de stock/cuentas. Separación necesaria: raíz/montaje y enlaces de recibo no quedan habilitados por este paquete.

## B5
Casos: orden/estabilidad y roundtrip, delta precio/moneda/cuenta/revisión cambian o invalidan la Review pero no el intent; owner/generación cruzados, descriptor ajeno, ingreso/pago, importe inválido no preparan plan; byte alterado, payload/cuenta/revisión alterados o diccionario de dos nodos incompleto no verifican. Test dirigido :maintenance:test, preservar XML original. Sin Android ni datos reales. W07/pagos/stock/Auto/Noche OFF; no ampliar Apply. READY propio separado y guardia antes de B6.
