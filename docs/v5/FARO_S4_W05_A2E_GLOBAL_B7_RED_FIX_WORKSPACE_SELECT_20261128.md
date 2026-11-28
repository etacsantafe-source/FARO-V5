# FARO V5 — W05-A2E global · B7 RED_FIX de selección de conversación existente

Fecha: 2026-11-28. Rama `work/s3-night-20261102`; unidad `S4_W05_A2E_GLOBAL_INVENTORY_DEV_ACCEPTANCE`.

## B7 — RED_FIX, NO PASS

- Código B6 original: `9b8e8ffcbafb8c470bc9bb407748bd9609aacfe1`, alcance exact2 (nuevo test y workflow).
- Guardia de código: run `46183131604` **SUCCESS** al mismo SHA.
- CI global: run `46183131671` **FAILURE**, mismo SHA; XML JUnit originales del artefacto `15279210104` inspeccionados, **66 casos únicos, 65 PASS, 1 FAILED, errors=0, skipped=0**. No existe APK final ni prueba Android API35 de esta CI: pasos posteriores omitidos.
- Falla única: `S4W05InventoryGlobalDevAcceptanceTest.authenticatedTenSevenThreeThenRealSql15ReserveConsumeUndoReleaseToUi`, línea 426, `AssertionFailedError: expected <true> but was <false>`.
- Causa acotada verificada en código: tras completar reserva sobre la conversación `reservation15-dev-chat`, el test del host de consumo llama otra vez a `createAndSelect(chat, 1L, IdempotencyKey("select-reservation15"))`. La conversación ya existe y la clave de idempotencia se reutiliza con un contexto distinto; `createAndSelect` no devuelve `Saved`. Esta es una falla del fixture de aceptación, no evidencia de bug del stock.
- RED_FIX propuesto: dentro del **mismo** archivo test, reemplazar **solo esa segunda llamada** por `host.chatSelection.select(chat, IdempotencyKey("global-select-consumption15"))`, conservando el `assertTrue(... is ConversationSelectionResult.Saved)`. La primera creación de conversación en el host de reserva se preserva.
- Rutas de código para RED_FIX: **una** ruta, `v5/app/src/test/kotlin/ar/com/faro/v5/app/S4W05InventoryGlobalDevAcceptanceTest.kt`. No cambiar motor, host, política, UI, workflow, `main`, ni ampliar el permiso exact2 vigente.
- Requiere permiso documental de la misma unidad con `last_code_review.sha = 9b8e8ffc...`, `result = RED_FIX`, evidencia `## B7` y guardia SUCCESS **antes** de otro commit funcional. Preflight exacto en padre, writer CAS verificado, luego commit y liberación.
- Reejecutar la CI exacta, guard y comprobar todos los XML originales sin fallos ni skips, APK DEV aislada y emulador API35 200%. Solo entonces considerar B7 PASS. Si surge otra falla, emitir nuevo RED_FIX acotado, no fingir PASS.
- Limitación independiente que debe declararse en B7 global: el test nuevo utiliza compra10 y recepción7 desde snapshot histórico autenticado para preparar la base; los cutovers SQL12→15 y los actos RESERVE→CONSUME→UNDO→RELEASE sí se ejecutan en host DEV real. No afirmar compra/recepción por Apply dentro de ese mismo test.

Writer: recuperación manual explícita aprobada por el usuario 2026-11-28, commit de lock `29ffd8d6e29392b8e605aa4d8511554f2ded82b3`; nuevo lock de documentación época 2240. No V2 productiva, pagos ni Auto/Noche.
