# A3B0 · Planificador de Cocina SQL16 DEV, sólo lectura
Unidad S4_W05_A3_A3B0_KITCHEN_DEV. No es READY por sí mismo. Depende de A3A2 DEV ya cerrado.

## B1 — Evidencia diferencial
Reusar la preauditoría A3B0 de 2026-11-28. Cocina y el viejo saldo SQL15 son válidos por separado, no juntos: abrir dos snapshots permitiría mezclar épocas. El capturador de stock legado acepta schema16 exacto sobre la conexión actual.

## B2 — Reutilización
Reusar HouseholdRecipe.preview, la proyección FaroV5Household15StockPositionProjection y la custodia protegida P2/A3A2. No copiar V4.4 ni crear ledger. No mezclar unidades ni compra pendiente con stock recibido, ni garantizar lotes desde saldo agregado.

## B3 — Alternativas
Descartar caché, SQL15 ajeno al pin y reservar durante preview. Leer ambas vistas en una transacción DEFERRED WAL-aware, con mismo pin, raíz y grant revocable; exportar a la composición confiable sólo datos, no conexión ni ruta. Proyectar por principal; leer no concede Apply.

## B4 — Alcance y rutas
Último PLAN no CANCEL por menú, ventana acotada, cantidades por porciones y unidades exactas, faltante/sobrante estimado y compra pendiente informada por separado. El lote especificado exige validación posterior A3B1. No consumir ni reservar stock ni pagar.
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevPinnedHouseholdSession.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt
- v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household16KitchenPlanningRead.kt
- v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16KitchenPlanningReadTest.kt
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- .github/workflows/faro-v5-s4-w05-a3b0-kitchen-plan-read.yml

## B5 — Disposición
GO read-only tras guardia y READY exacto. Probar snapshot real SQL16 con Cocina y gate revocable, inventario fixture 10 comprado/7 recibido/2 reservado, pendiente 3, faltante, ventana de fechas, principal y unidad aislados, confirmado vacío frente a no disponible y ausencia de mutaciones. Separar prueba física de aceptación posterior A3C1/A3D. Producción y Auto/Noche OFF.
