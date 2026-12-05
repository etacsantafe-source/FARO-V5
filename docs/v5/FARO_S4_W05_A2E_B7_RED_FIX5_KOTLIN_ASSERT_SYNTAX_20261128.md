# FARO V5 — W05-A2E global B7 RED_FIX5 · cierre de aserción Kotlin

Fecha 2026-11-28. Unidad `S4_W05_A2E_GLOBAL_INVENTORY_DEV_ACCEPTANCE`, rama `work/s3-night-20261102`.

## B7 — RED_FIX5, NO PASS

- Código previo `bbe099955cd6c25d8ce37a7ce2a5fb99a19fc86e`, solo test global; guardia `46188338573` **SUCCESS**, permiso exact2 del padre READY.
- CI `46188338562` **FAILURE** para ese SHA. Log ORIGINAL del job `141113196793`: `Kotlin compiler: SYNTAX`, `Syntax error: Expecting an argument.`, archivo `S4W05InventoryGlobalDevAcceptanceTest.kt:209`, en `:app:compileV2CoreDevUnitTestKotlin`. La compilación se interrumpió antes de pruebas JVM de app, emulador API35 o verificación final APK; no acreditar 83/83.
- Causa comprobada por inspección del archivo en ese SHA: después de `host.executeAfterExplicitConfirmation(approveAny(...).context()),` quedó **sin cerrar** la llamada `org.junit.jupiter.api.Assertions.assertInstanceOf(` de compra. El bloque `.use` comienza en `val purchaseCommitted: ReviewedConversationApplyResult.Committed`, y el cierre `}` sigue sin el paréntesis `)` previo.
- RED_FIX mínimo de B6: en el archivo de prueba exacto `v5/app/src/test/kotlin/ar/com/faro/v5/app/S4W05InventoryGlobalDevAcceptanceTest.kt`, insertar una línea `            )` inmediatamente tras la llamada `executeAfterExplicitConfirmation(...),` correspondiente a compra, antes del `}` del `use`. Conservar el `assertInstanceOf` de recepción y los tipos explícitos COMMITTED.
- No tocar `v5/` productivo, contratos, motores, el workflow ni derechos. El workflow actual espera 83 XML originales únicos (67 + 8 compra + 8 recepción); exigir todos PASS con 0 failure/error/skip y G15 físico NOT_RUN; APK aislada y API35 font200 comprobados antes de B7 final. Revalidar preflight exact2, guardia documental previa y CAS writer; liberar writer para CI.
- A2E sigue OPEN hasta B7 global verificado. V2 productiva, pagos, stock real y Auto/Noche OFF.
