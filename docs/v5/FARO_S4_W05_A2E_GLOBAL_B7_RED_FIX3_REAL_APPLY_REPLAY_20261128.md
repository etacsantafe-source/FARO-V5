# FARO V5 — A2E global B7 RED_FIX3 · doble confirmación artificial de compra

2026-11-28, unidad `S4_W05_A2E_GLOBAL_INVENTORY_DEV_ACCEPTANCE`, rama `work/s3-night-20261102`.

## B7 — RED_FIX3, NO PASS GLOBAL

### Evidencia original verificada
- B6 adicional `3e169a850a101f10e075f46485bbba51e200b80e`: sustituyó la compra10/recibo7 sintéticos por `S4W05ManualPurchaseDevApplyHost` y `S4W05StockReceiveDevApplyHost` reales SQL12, incluyendo FBS2v9 de cinco stores capturados desde copia cerrada, SQL13/14/15 cutovers reales y posterior cadena stock.
- Guardia `46186926389` **SUCCESS** con ese SHA; CI `46186926381` **FAILURE** al mismo SHA.
- Artefacto JUnit XML original `15280007954`, ZIP SHA256 `a0d6b19f3edfca229b972c22c1aa399cc5dedc706bbcdf8d6d5e6200a9e0d688`: **66 casos únicos / 65 PASS / 1 FAILED / 0 errors / 0 skips**, sin Android ni APK verificado por abortar Gradle.
- Única falla en `S4W05InventoryGlobalDevAcceptanceTest.kt:209`: `AssertionFailedError`, esperaba que **un segundo** `host.executeAfterExplicitConfirmation(committed.review.context())` regresara el mismo resultado COMMITTED, pero el host devuelve **`Denied(reason=purchase_confirmation_unavailable)`**. El **primer Apply real de compra10 sí COMMITTED** (receipt/transaction/fingerprint originales dentro del XML). No se demuestra error del ledger ni necesidad de repetir el Apply.
- La afirmación extra en test era incompatible con la defensa del host contra confirmaciones duplicadas; no relajar política ni generar segunda compra. Quitar la aserción de replay del bloque de compra, conservar el primer recibo COMMITTED. Revisar/eliminar la aserción semejante sobre recepción (el test ya comprueba pendiente10→3 tras su primer Apply); no eliminar las pruebas unitarias específicas de idempotencia y retry.

### Remediación B6 exact2 y refuerzo mismo-SHA
1. En `v5/app/src/test/kotlin/ar/com/faro/v5/app/S4W05InventoryGlobalDevAcceptanceTest.kt`, mantener ambos hosts reales, captura autentificada y oráculos, retirar exclusivamente las 2 comprobaciones de `executeAfterExplicitConfirmation` repetidas tras COMMITTED. La prueba comprueba recibos no iguales, Workspace COMMITTED, compra10, recibido7, saldo3 y secuencia SQL12→15 real.
2. En `.github/workflows/faro-v5-s4-w05-a2e-global-inventory-acceptance.yml`, ampliar la regresión JVM en el mismo SHA con clases certificadas `S4W05ManualPurchaseDevApplyHostTest` (**8 casos**) y `S4W05StockReceiveDevApplyHostTest` (**8 casos**); el oráculo XML pasa de 67 a **83 casos únicos esperados** (67+8+8) con failures/errors/skips=0.
3. Preflight exact2 del padre autorizado, writer global CAS adquirido/liberado, guardia y CI del nuevo SHA; si resulta PASS, XML originales, APK DEV, API35 font200 y B7 adversarial. No sumar XML de otros runs ni presentar G15 como PASS.
4. Si se descubre falla funcional en captura/restauración de los Apply reales, documentar nuevo RED_FIX con causa original o STOP para delta B1–B5; no falsear stock ni inyectar COMPLETED sintético.

V2 productiva, stock real, pagos, APIs pagas, Auto/Noche OFF; G15 físico NOT_RUN. A2E permanece OPEN hasta B7 PASS verificable.
