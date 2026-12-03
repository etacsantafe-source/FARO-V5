# A3B1 · Preparación con consumo multiingrediente indivisible SQL16 DEV
Unidad S4_W05_A3_A3B1_KITCHEN_ATOMIC_PREPARE_DEV. Base a97d9d5e0f35dc39db54d6b3c9b607b24591b7bc. Sólo contrato diferencial; READY separado.

## B1 — Evidencia
A3B0 B7 3/3 calculó faltantes sin modificar stock; A3A2 B7 certificó Review/Apply, receipt, idempotencia y recuperación SQL16 DEV. prepared_food.mark_prepared existe N-037. El writer de stock actual opera por una sola línea e impone revisión, lotes/compra, disponibilidad no reservada y readback, pero lee versión15. Kitchen16 almacena PREPARED y relación de cada CONSUME con FK al receipt de la preparación. No hay prueba actual de todo-o-nada de múltiples ingredientes. Fixture nativo reutiliza las filas coherentes de compra/recepción sintética del patrón g5SeedAllKitchenSections antes de autenticar el destino (no cuentan como compra A3D).

## B2 — Reutilización
A3B1 B1–B5 2026-11-28, V4.4 diferencial P03 sin copiar código, patrón SQL15 ConsumptionSqlWriter, receta escalada A3A0, confirmación y custodia A3A2. Mantener estructura SQL16 y contrato de un solo receipt. No heredar permiso stock.consume ni simular recepciones reales fuera del fixture.

## B3 — Alternativas
No hacer N Apply, saga ni actualización Productiva. Añadir modo lector versión16 explícito al writer ya probado y conectarlo a un único binding prepared_food.mark_prepared dentro del mismo Reality.run. Revalidar receta/evento, receta/mutable expected revision, menú exacto si se indicó, ledger expected, lotes y agregado por ingrediente, disponible sin reserva. Orden canónico y event ids derivados de la misma transacción; emite PREPARED y links con su único COMMITTED. Si falla una fila o se revoca, el kernel revierte todas. Datos no estimados no se convierten en preparados/sobrantes; A3C0 es separado. Undo grupal debe autenticar la nueva preparación realmente COMMITTED, por eso sigue una unidad dependiente antes de cerrar A3B1.

## B4 — Rutas exactas
- v5/owner/household/src/main/kotlin/ar/com/faro/v5/owner/household/api/HouseholdKitchenPreparationReview.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold16KitchenPreparationApplyPort.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold15ConsumptionApplyPort.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevRecipeSaveHost.kt
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- .github/workflows/faro-v5-s4-w05-a3b1-kitchen-atomic-prepare.yml
No tocar Android ni main/V4.4; todo sobre copia sellada SQL16 DEV real; pagos, producto, stock real y Auto/Noche OFF.

## B5 — Disposición adversarial
GO limitado para batch confirmado y recuperación por recibo exacto tras guard/READY. Probar dos lotes/ingredientes, rechazo si falta el último, inyectar corte o fallo después de insertar el primero y comprobar cero consumos parciales, reintento recibo único, cambio de revisión/cancelación/propietario, lote/unidad incorrectos, conteo de stock y enlaces, originales intactos. El hook de fallo sólo se permite en el host de prueba aislado; no activa escrituras con un booleano ni segundo writer. No cerrar A3B1 mientras falte su Undo/test integral.
