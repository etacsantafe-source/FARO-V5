# A3A2 · Alta y edición de receta con recibo AtomicApply en SQL16 DEV
Unidad `S4_W05_A3A2_SQL16_DEV_RECIPE_SAVE`. Base `50ad94252264af527b3cc5706d96dd83fd14164a`, guardia 47214555236 SUCCESS, writer RELEASED 2914, permiso previo consumido.

## B1 — Evidencia
La sesión física de cinco BD con scope vencible y lock interproceso pasó 7/7, sin escritor. No existe binding de negocio N-037 aunque el catálogo ya identifica recipe.save. Reality16 posee tablas append-only, revisión única y FK diferida de recipe.transaction_ref a execution_receipt. Workspace existente admite aprobación canónica y plan verificado, pero su opener común usa el driver con CREATE; RealityStore.resolveAttemptIdentity puede persistir PREPARED fuera de run. Ninguno se debe abrir como escritor de forma genérica. Referencias: B7 Household, A3A2 B1–B5 histórico, Sql16DevBootstrapCutover, RealityStore, ConversationWorkspaceStore, ApplyTransactionExecutor, ReviewedConversationApplyCoordinator, S4W05StockConsumptionDevApplyHost.

## B2 — Comparación
Reusar contrato A3A2 y matriz P03 V4.4→V5. No copiar V4.4: el flujo confiable es review canónico Workspace V2, confirmación humana y recibo AtomicApply en Reality. Reusar HouseholdRecipe y el catálogo BuiltIn. Reusar la misma custodia física y cuarentena del paquete previo y su comprobación de ruta/inodo/historia. No montar perfil SQL15 ni habilitar otros ejecutores.

## B3 — Alternativas
Descartar inserts/sagas sin recibo, un segundo FileLock, bandera genérica de escritura, opener con CREATE, mutación mediante una lectura y reejecución tras UNKNOWN. Elegir host privado Kotlin/JVM bajo la misma custodia DEV: los tres almacenes restantes siguen SQLite READ_ONLY; los dos escribibles abren con NOFOLLOW sin CREATE ni migración, sólo después de check de pointer completo, fence, pin externo y foreground. Se usa el coordinador/kernel ya existente, sin dependencias externas nuevas ni Android por arrastre.

## B4 — Alcance funcional
Alta expectedRevision 0 y edición CAS de revisión por principal/recipe_ref; no resucitar DELETE, no borrar ni planificar en esta unidad. Plan canónico acotado y ligado a generación, principal, conversación, época y request; un nodo recipe.save sin Outbox. El host ofrece submit, aprobación explícita, Apply y reconciliación exclusiva de recibo; no exporta Workspace, conexión, ruta, gate ni Store. Revalidar antes de PREPARED, de ejecutar y de COMMIT. La fila de receta y los ingredientes van en la misma transacción que el único recibo. Mantener originales y prohibiciones OFF. Rutas exactas (READY separado):
- `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt`
- `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevRecipeSaveHost.kt`
- `v5/maintenance/build.gradle.kts`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold16RecipeSave.kt`
- `v5/owner/household/src/main/kotlin/ar/com/faro/v5/owner/household/api/HouseholdRecipeSaveReview.kt`
- `v5/workspace/src/main/kotlin/ar/com/faro/v5/workspace/ConversationWorkspaceStore.kt`
- `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt`
- `.github/workflows/faro-v5-w05-a3a2-recipe-save.yml`

## B5 — Auditoría y aceptación
GO acotado bajo la guardia de este doc, un nuevo READY con rutas exactas, preflight y writer CAS. Workspace real existente en fixture, selección y aprobación separadas, prueba nativa de alta/edición/versiones, reintento mismo recibo, sin aprobación o con principal/epoch ajeno no escribe, revisión obsoleta no genera recibo, fallo al cerrar no libera custodia. Corte JVM entre COMMIT y reconciliación: al restaurar se reconcilia el receipt existente, no se ejecuta otra vez. Originales, pagos, finanzas, stock y Outbox sin cambios; repetir sólo regresiones alcanzadas por cambios de custodia. Revalidar gate de primer PREPARED y evitar lecturas Workspace dentro del mutex Reality. Linux/JDK21 DEV, no APK ni Moto G15. No aprobar A3A2 global hasta cubrir delete, menús y Undo.
