# FARO V5 — W05-A2E global B7 RED_FIX2 · reloj as-of de lectura

Fecha: 2026-11-28. Unidad: `S4_W05_A2E_GLOBAL_INVENTORY_DEV_ACCEPTANCE`, rama `work/s3-night-20261102`.

## B7 — RED_FIX2, NO PASS global

- Código anterior tras RED_FIX1: `3087a514283b940044a858176ff0decb1f016cd1`; guardia `46184249873` **SUCCESS**.
- CI A2E run `46184249877` **FAILURE**; artefacto XML original `15279371817`: **66 casos únicos, 65 PASS, 1 FAIL, 0 errors, 0 skips**. No hubo emulador API35 ni verificación final de APK porque la suite abortó en test.
- Única falla: `S4W05InventoryGlobalDevAcceptanceTest.authenticatedTenSevenThreeThenRealSql15ReserveConsumeUndoReleaseToUi`, línea 476, esperaba `FaroV5StockReadResult.Verified` pero obtuvo `Hidden`.
- La selección existente del chat fue corregida y el flujo avanzó hasta el readback posterior a RESERVE→CONSUME→UNDO→RELEASE.
- Causa reproducible en el test: abre el lector con `clockMs = { 100L }` mientras el escenario histórico tiene compra confirmada en `3000L` y recibos/movimientos posteriores. El proyector `FaroV5Household15StockPositionProjection.project` requiere `confirmedAtMs` y cada `recordedAtMs` en `0..asOfMs`; por diseño devuelve `Hidden.UNAVAILABLE` para un reloj anterior al historial. No se debe relajar esta protección.
- Corrección **solo de fixture de test**: en la construcción final de `FaroV5Household15DevStockReadHost` de `S4W05InventoryGlobalDevAcceptanceTest.kt` cambiar `{ 100L }` por `{ 100_000L }`; asegurar que las lecturas DENIED y STALE posteriores sigan negativas. No tocar ninguna función del kernel ni de proyección.
- Alcance funcional RED_FIX2: una sola ruta, `v5/app/src/test/kotlin/ar/com/faro/v5/app/S4W05InventoryGlobalDevAcceptanceTest.kt`; mantener permiso exact2 B1-B5 de A2E. Requerir preflight en padre, writer global CAS epoch 2244 o posterior, liberar writer durante CI.
- Después de publicar el fix, ejecutar nueva CI y guardia al SHA exacto; verificar XML originales sin failures/errors/skips, APK aislada, emulador API35 200%, manifiesto y SHA256. Si falla, documentar siguiente RED_FIX sin acreditar B7 PASS.
- LIMITACIÓN A2E independiente de este fix: el escenario inicial compra10/recepción7 procede de snapshot histórico autenticado, no de Review/Apply en el mismo test; los cutovers SQL12→15 y reserva/consumo/Undo/release posteriores sí son reales en DEV. No certificar E2E íntegro de compra/recepción en la misma generación hasta contar con evidencia.

V2 productiva, stock real, pagos, Auto/Noche, APIs pagas y G15 físico OFF/NOT_RUN.
