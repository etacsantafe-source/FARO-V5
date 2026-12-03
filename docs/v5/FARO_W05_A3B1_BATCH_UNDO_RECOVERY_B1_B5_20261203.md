# A3B1 · Undo grupal y recuperación de preparación SQL16 DEV
Unidad S4_W05_A3_A3B1_KITCHEN_BATCH_UNDO_RECOVERY_DEV. Depende del B7 de preparación batch. No READY en este documento.

## B1 — Evidencia
A3B1-batch monta preparación más subconsumos en una sola Reality/receipt, sin stock productivo. Faltan Undo de preparación y demostrar recuperación de su propio receipt ante muerte de JVM antes/después de COMMIT. El esquema SQL16 distingue PREPARED/UNDO, permite vínculo al origen, y el ledger ya valida referencias CONSUME_UNDO.

## B2 — Reutilización
Reusar contrato A3B1 de 2026-11-28, V4.4 P03 sólo lectura y las validaciones de origen A3A2, no los permisos de stock.consume. La prueba de crash de recipe.save aporta classpath y frontera Workspace; el nuevo fixture debe probar las dos fronteras para batch, no contar aquel caso como dato de stock.

## B3 — Alternativas
Se descarta Undo por cada ingrediente o borrar eventos/recibos. Una sola compensación N-016 independiente, a partir de la preparación y receipt COMMITTED exactos. Releer subconsumos enlazados y sin reversión, identidad de lote/unidad/principal y recepciones netas. Denegar si existen eventos de sobrantes/uso del mismo preparado o si una línea contradice el origen. Apuntar todas las devoluciones CONSUME_UNDO al evento original y un solo PREP UNDO que comparte el nuevo receipt. Verificar relectura de ledger intermedio y jamás reejecutar tras UNKNOWN.

## B4 — Rutas exactas
- v5/owner/household/src/main/kotlin/ar/com/faro/v5/owner/household/api/HouseholdKitchenUndoReview.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold16KitchenPreparationApplyPort.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevRecipeSaveHost.kt
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- .github/workflows/faro-v5-s4-w05-a3b1-kitchen-batch-undo.yml
Sólo Linux copia SQL16 DEV. Stock real, pagos, Apply ampliado, Auto/Noche y producto OFF. No tocar main, V4.4, APK ni teléfono. A3C0 sigue separado: alimentos preparados/cantidades reales/uso de sobrantes.

## B5 — GO condicionado a la guardia y al nuevo READY
Matar JVM tras primera fila nativa antes de COMMIT y verificar cero consumos/receipts de preparación, UNKNOWN no reejecutable. Matar JVM tras COMMIT y antes de reflejar receipt en Workspace: recuperar el mismo receipt y exactamente el batch; después Undo separado devuelve todo con segundo receipt sin duplicar; otros grants/recibos no autorizan. Conservar los originales, no mezclar prueba del fixture DEV con compra o Android reales. Cierre A3B1 sólo después de estas pruebas y B7 del batch.
