# W05-A3A2 · Alta y edición de recetas SQL16 DEV con recibo AtomicApply

## B7 — PASS 5/5 con XML originales
Unidad `S4_W05_A3A2_SQL16_DEV_RECIPE_SAVE`. B6 `5a547dddc4610ae694ff218de7bfc541b2402708` guard 47216590720 SUCCESS y CI 47216591212 4/5. El hijo de prueba no encontró :maintenance; RED_FIX `4740d5f0dd8d3580ef89c2869375fd3f239f56cc` guard 47217829761 SUCCESS. Corrección acotada `2fe4c5c2d9fc3832baabfb487a4ee2743c3c83da`: suite pasa el classpath real al hijo, sin cambio de producto.
CI 47218040761 SUCCESS, job 144652622509, guard 47218040807 SUCCESS. Artefacto original 15777674468 del SHA exacto. ZIP SHA-256 `83b787771f483afd80a3ed417a661d1536b1541399fb9ba68dd64822dbd9d2ae`, XML SHA-256 `ba68f54c21e853026c8a5d10e026ba77dfe257cb7571a7f04824fbaff59f0fe5`. Cinco nombres comprobados; 5 tests, 0 fallos, 0 errores, 0 omitidos.

- `a3RecipeSaveCommitsCreateEditAndRetriesSameReceiptWithoutSideEffects` PASS
- `a3RecipeSaveRejectsStaleRevisionAndForeignOwnerEpochBeforePrepared` PASS
- `a3RecipeSaveRecoversCommittedReceiptAfterChildHaltsBeforeWorkspaceReconciliation` PASS
- `a3SessionReadsKitchenWhileSameRootLockExcludesOtherProcess` PASS
- `a3SessionClosesNativePartialOpenBeforeOwnerReleases` PASS

Alta, edición y consulta tras reapertura de la misma copia SQL16 DEV; aprobación explícita Workspace V2, filas e ingredientes enlazados al mismo recibo COMMITTED, misma identidad al reintentar, stale/otro principal/época rechazados antes de PREPARED. Hijo JVM detenido realmente tras COMMIT de Reality y antes de confirmación Workspace: al reabrir con epoch nuevo se reconcilió el recibo original y quedó una sola revisión. Sin cambios de stock, finanzas, outbox ni originales. Las otras tres BD sólo se verificaron en lectura con fixtures; no se certificaron Android/G15 ni las guardias globales de W05. W05 y A3A2 siguen abiertos. Siguiente contrato diferencial: docs/v5/FARO_W05_A3A2_KITCHEN_LIFECYCLE_B1_B5_20261203.md.
