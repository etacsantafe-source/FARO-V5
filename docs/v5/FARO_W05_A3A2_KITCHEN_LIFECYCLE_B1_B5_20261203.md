# A3A2 · Ciclo de vida de recetas y menús SQL16 DEV
Unidad `S4_W05_A3A2_SQL16_DEV_KITCHEN_LIFECYCLE`. Auditoría diferencial que se publica junto al B7 de recipe.save. No autoriza production ni permiso READY por sí misma.

## B1 — Evidencia
recipe.save ya cubre alta/edición con review, recibo, recuperación y custodia. Pendientes de A3A2: recipe.delete, meal.plan y meal.cancel. Catálogo N-037 y esquema SQL16 actuales ya declaran las tres operaciones y DDL append-only de DELETE/PLAN/CANCEL con claves de recibo diferidas. Undo requiere otro tipo de autoridad, el recibo fuente COMMITTED, y depende de los nuevos orígenes de esta unidad; no se declara cubierto aquí.

## B2 — Reutilización
Reusar contrato A3A2 2026-11-28 y comparación P03 V4.4→V5 (sin copiar V4.4). Reusar espacio Workspace, Plan/Review, locks de root, pin externo y el AtomicApply de recipe.save con binding por operación, sin heredar su consentimiento. Preservar SAVE v1 para lectura de revisiones y recibos previos.

## B3 — Alternativas
No borrar ni modificar filas histórico/stock, no abrir otro escritor y no dar permiso de menú a quien sólo puede guardar recetas. Modelo elegido: comandos distintos por OperationId, revisiones append-only bajo AtomicApply, CAS de referencias y autorización explícita de cada acción antes de persistir PREPARED y de COMMIT. Cancelar toma la receta/evento, cantidad y fecha del último PLAN canónico, no de datos duplicados transmitidos. Consulta de dependencia del borrado contrastada en SQLite de diseño: PLAN vigente sobre una revisión histórica bloquea; CANCEL posterior o principal ajeno no bloquean. Eso no es B7.

## B4 — Unidad y rutas exactas
DELETE requiere la versión SAVE vista y ningún PLAN vigente de ese principal ligado a cualquier revisión. PLAN requiere receta CURRENT exacta y fecha no anterior al día del host, con CAS de menú; CANCEL sólo el último PLAN observado. No mutar inventario, finanzas, pagos ni Outbox. Mantener el scope Linux DEV y no exponer SQL, ruta ni autoridades en Android. B6 exacto:
- `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevRecipeSaveHost.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold16RecipeSave.kt`
- `v5/owner/household/src/main/kotlin/ar/com/faro/v5/owner/household/api/HouseholdKitchenLifecycleReview.kt`
- `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt`
- `.github/workflows/faro-v5-w05-a3a2-kitchen-lifecycle.yml`

## B5 — Disposición adversarial
GO limitado condicionado a B7 y guardia del checkpoint de recipe.save, nuevo READY exacto y preflight. Verificar SQL nativa: alta y cancelación de menú, revisión y receipt únicos, denegación de recipe.delete con menú vigente apuntando a una versión anterior, DELETE después de CANCEL, fecha pasada, revisión stale, consentimiento por operación y aislamiento de principal, sin efectos de inventario/o finanzas. Regresión de SAVE tras el cambio común. Undo se mantiene abierto: validar autorización nueva, prueba de linaje y compatibilidad con límite de UndoExecutePayload.MAX_SOURCE_BYTES=8192 antes de emitirle permiso. W05 global no está cerrado.
