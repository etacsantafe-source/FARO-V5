# A3B0 · Planificador de Cocina SQL16 DEV, sólo lectura

## B7 — PASS 3/3 con originales

Código `4be5064a0bebe2bf67480874900961cd54f4bae0`, CI 47222379325 SUCCESS, job 144667705742, guard 47222380692 SUCCESS. Artifact 15782484475 del mismo SHA; ZIP `bf3215c086ff56f0d6727fea706ccd7dcdfe3abe12783c97f35fde96736bcea5`. Originales:
- maintenance/build/test-results/test/TEST-ar.com.faro.v5.maintenance.Sql16DevOwnerOperationPhaseBindingT2Test.xml: fe678b62ae8afc5ff18029953f6bc462a74ef7b90279361b8b369a551f104aa4
- store/generation/build/test-results/test/TEST-ar.com.faro.v5.generation.FaroV5Household16KitchenPlanningReadTest.xml: 5cb836123fcb09fc381d355d8588d9940c3647e8513c090aae53af3393d91fc6

Tres pruebas, 0 fallos/errores/omitidos: a3KitchenPlanningReadsBothViewsUnderOnePinnedReadOnlyCustody, dayWindowAggregatesServingsOncePreservingPendingAndReservedStock, emptyCoverageInvalidWindowsAndDifferentUnitsAreNotConfused. Captura nativa de menú e inventario bajo un solo snapshot SQL16 y gate revocable, sin nuevos recibos ni cambios en los originales. Fixture de proyección: 10 comprado/7 recibido/2 reservado ⇒ 5 disponibles; porciones exigen 6 ⇒ faltante 1; los 3 pendientes no cuentan. Ventana acotada, separación de unidades/principales, menú cancelado excluido y vacío confirmado distinto de no disponible. Las cantidades por lote aún deben verificarse al preparar. No es una recepción/consumo auténtico del escenario de inventario; esa aceptación corresponde a A3D. Producción, stock real, pagos y Auto/Noche OFF. No Android físico. Siguiente A3B1.
