# A3C0 · Preparados y sobrantes confirmados SQL16 DEV
Unidad S4_W05_A3_A3C0_PREPARED_FOOD_SQL16_DEV. Requiere B7 y guard de A3B1 completo. No READY.

## B1 — Evidencia
A3B1 registra una preparación auténtica COMMITTED, vínculo a ingredientes y Undo grupal. A3B0 es estimación de requerimientos, no existencia real. SQL16 incluye CONFIRM_LEFTOVER, USE y UNDO, revision por preparación, vínculos de origen/unidad y FK diferida al receipt. N-037 ofrece prepared_food.mark_prepared y prepared_food.use.

## B2 — Reutilización
Reusar roadmap y A3C0 B1–B5 de 2026-11-28, V4.4 sólo diferencial, Workspace/AtomicApply/receipt, perfil DEV/pin y Undo N-016 con origen autenticado. Conservar FBS2v13 y evitar nueva migración.

## B3 — Alternativas
No estimar un saldo de preparado, no volver a ingresar ingredientes comprados y no inferir conversión de unidades. CONFIRM_LEFTOVER es un segundo acto humano con medición explícita, prep autenticado COMMITTED y capacidad específica distinta de consumo de ingredientes aunque comparta OperationId; prepared_food.use requiere su propio consentimiento. Materializar en ledger separado, append-only; consumir sólo de un lote confirmado del mismo principal/unidad. Undo verifica el receipt de dicho acto y compensa el ledger separado, no materias primas.

## B4 — Rutas exactas
- v5/owner/household/src/main/kotlin/ar/com/faro/v5/owner/household/api/HouseholdPreparedFoodReview.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold16PreparedFoodApplyPort.kt
- v5/owner/household/src/main/kotlin/ar/com/faro/v5/owner/household/api/HouseholdKitchenUndoReview.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevRecipeSaveHost.kt
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- .github/workflows/faro-v5-s4-w05-a3c0-prepared-food.yml
Revisión CAS por preparación, una confirmación vigente y una medida por preparación para no contabilizar los mismos sobrantes dos veces, vínculo con origen, autorización foreground, saldos no negativos. Rechazar Undo de confirmación si tiene usos vigentes, y Undo de preparación si hay historial de sobrantes. Mantener producción, pagos, stock real y Auto/Noche OFF; nada físico ni APK.

## B5 — GO condicionado a A3B1 y READY
Probar medición después de prep/receipt, lote/medida/rev/principal exactos, denegación sin consentimiento o por falta de saldo, mismos receipts al reintentar, conciliación, Undo de uso/confirmación autorizados, sin reingreso de materias primas ni Outbox, cero efecto por estimación o reloj. Decisiones editables sólo con nuevo Review y acto humano.
