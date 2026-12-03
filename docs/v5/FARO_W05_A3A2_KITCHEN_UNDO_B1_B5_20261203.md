# A3A2 · Undo compensatorio de recetas y menús SQL16 DEV
Unidad S4_W05_A3A2_SQL16_DEV_KITCHEN_UNDO. No READY en este documento. Requiere B7 de recipe.save y de las tres acciones de ciclo con sus guardias y writer libre.

## B1 — Evidencia
N-016 undo.execute figura como undo-coordinator, REALITY_MUTATION, BINDABLE. Los recibos de SAVE/DELETE/PLAN/CANCEL y sus intentos COMMITTED permiten verificar el origen y estado exacto. Los eventos tienen revisiones y FK diferida al recibo. No borrar ni modificar históricos.

## B2 — Reutilización
Contrato A3A2 2026-11-28 y patrón S4W05StockConsumptionUndoDevApplyHost: origen Workspace sellado, receipt y attempt Reality, nuevo review y autorización independiente. No reusar permiso de consumo o autoría SQL15 ni copiar V4.4. UndoExecutePayload embebe payload original de hasta 8192 bytes, menor que el máximo de SAVE.

## B3 — Alternativas
Rechazar truncar recibos, reutilizar grants de la acción original o compensar inventario en este alcance. Elegir locator canónico DEV acotado ligado a context/receipt/digest del payload. El host recupera la revisión COMMITTED y sobre auténtico, compara operación/principal/conversación/generación/recibo/huella, y reconstruye la compensación desde filas SQLite dentro de una nueva transacción. El locator no prueba autoridad ni habilita escritor. No cambiar N-016 ni codec genérico; los otros hosts rechazan este locator.

## B4 — Rutas y límites
SAVE inicial se compensa con DELETE sólo sin PLAN vigente; SAVE editado o DELETE se compensan restaurando la revisión SAVE previa sin cambiar referencias históricas. PLAN inicial se compensa con CANCEL; PLAN reprogramado y CANCEL sólo se restauran desde el PLAN inmediatamente anterior si receta y fecha siguen válidas y el origen es la última revisión. Rechazar Undo de Undo o cambio posterior. Autorización undo.execute independiente; sin cambios de stock, finanzas, outbox o producción. Rutas exactas:
- `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevRecipeSaveHost.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold16KitchenUndo.kt`
- `v5/owner/household/src/main/kotlin/ar/com/faro/v5/owner/household/api/HouseholdKitchenUndoReview.kt`
- `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt`
- `.github/workflows/faro-v5-w05-a3a2-kitchen-undo.yml`

## B5 — Evidencia a producir
GO compensatorio DEV sólo con guardia y READY propios. Probar alta, edición, baja, PLAN y CANCEL compensados, origen ajeno/recibo falso, cambio posterior, mismo request idempotente y nuevo recibo. Usar transaction scope, FK y proof COMMITTED; cero cambios de stock. A3A2 se evalúa sólo con B7 de las unidades funcionales y sus negativas; Android API35 se verifica en A3C1/A3D cuando corresponda.
