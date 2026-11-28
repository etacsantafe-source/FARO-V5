# FARO V5 — W05-A2E global B7 RED_FIX4 · tipo Kotlin de test

Fecha 2026-11-28. Unidad `S4_W05_A2E_GLOBAL_INVENTORY_DEV_ACCEPTANCE`, rama `work/s3-night-20261102`.

## B7 — RED_FIX4, NO PASS

- Código previo `4133791a40afce99619ffe8aa9c6776939b9760b`, solo test global y workflow exact2. Guardia `46187686191` **SUCCESS**, permiso del padre READY con B7 RED_FIX3.
- CI `46187686207` **FAILURE** a SHA exacto. Error original compilador Kotlin `CANNOT_INFER_PARAMETER_TYPE` / `Cannot infer type for type parameter 'R'` en `S4W05InventoryGlobalDevAcceptanceTest.kt:196`, `:app:compileV2CoreDevUnitTestKotlin`. El constructor `S4W05ManualPurchaseDevApplyHost(...).use { ... }` devuelve un valor genérico del assert JUnit, y Kotlin necesita el tipo de resultado esperado al retirar la aserción repetida.
- Artefacto parcial `15280616782`, ZIP digest `sha256:cd59c755f0f73c961adb0dd06590eb9fd358c0804321e7619e47c25ddbd2fc2a`; app JVM, Android API35 y APK final **NOT_RUN**. No se acreditan 83 pruebas ni aceptación global a partir de esta falla.
- RED_FIX exacto: anotar `val purchaseCommitted: ReviewedConversationApplyResult.Committed` y `val receiveCommitted: ReviewedConversationApplyResult.Committed` en el **mismo test**. No cambiar compra, recepción, política de replay, FBS2, SQL12→15 ni UI.
- El workflow aprobado ya incluye `S4W05ManualPurchaseDevApplyHostTest` 8 y `S4W05StockReceiveDevApplyHostTest` 8, con **83 XML únicos esperados** (67 originales + 16), y debe permanecer sin modificaciones para este RED_FIX.
- Requerido: guardia documental SUCCESS, preflight parent, writer CAS, commit solo en `v5/app/src/test/kotlin/ar/com/faro/v5/app/S4W05InventoryGlobalDevAcceptanceTest.kt`, liberar writer, CI completa same-SHA, XML originales sin duplicados/errores/skip, emulador API35 font200 y APK aislada; B7 final solo luego de todas las verificaciones. Ante nuevo fallo, registrar su causa exacta.
- Sin V2 productiva, stock real, pagos, Auto/Noche ni APIs pagas. G15 físico NOT_RUN.
