# A3C1 · Operador Android DEV de recetas y menús

## B7 — PASS acotado
SHA 18fd7d040ac5fe3a28f9ec086f652ad5289fe45f; guardia 47241460358 SUCCESS; [CI 47241460279](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47241460279) SUCCESS; artefacto original 15792051193; ZIP SHA-256 b478d382206136d15afe1705258d9f656db8959d3a2a55239224878f481f1e22.
- app/build/outputs/androidTest-results/connected/v2CoreDev/TEST-test(AVD) - 15-_app-.xml · SHA256 90fbc2e405c451de3876992b921674647fb2e02a0d769c4ab7512434b707b1a8 · kitchenReadsRealSql16ReceiptsAtFont200AndRevokesOnPause, kitchenDeniesMissingTicketAndDoesNotCreateSql16Root, recipeAndMenuEditsRequireThreeGesturesAndBackgroundRevokesApprovedDraft
- maintenance/build/test-results/test/TEST-ar.com.faro.v5.maintenance.Sql16DevOwnerOperationPhaseBindingT2Test.xml · SHA256 07f70f12b343b7ea45948e0b5cdf068a0eafbe811c659c8a015f28b8bf69927a · a3RecipeSaveCommitsCreateEditAndRetriesSameReceiptWithoutSideEffects

API35 3/3 a fuente 200%: crear/editar/eliminar receta y planificar/cancelar menú, con observación de recibo durable por acción, cero cambios de Reality al revisar o aprobar, cero preparación/consumo/preparados, admisión separada de lectura y revocación al salir antes de confirmar. Dos regresiones de lectura y 1/1 Linux de SQL16 recipe.save. RED_FIX precedente 77893c7e falló navegación, la corrección no cambió autoridad. La UI aún no confirma preparación ni muestra todo su historial dinámico; A3C1 y A3D siguen OPEN. Sin acciones en producción/Moto G15.
