# FARO V5 — W05-A2E global · B7 scoped CI 67/67 y brecha final de cobertura

Fecha 2026-11-28 (Argentina). Unidad `S4_W05_A2E_GLOBAL_INVENTORY_DEV_ACCEPTANCE`, rama `work/s3-night-20261102`.

## B7 — RED_FIX global por cobertura, con CI scoped PASS (NO A2E global CLOSED)

### Evidencia certificada del código
- SHA del test+workflow y dos RED_FIX acotados: `5044e9f5935259076b5851f316519c3ce4e7d5e8` (último cambio funcional **solo en test**). Primera corrección `3087a514283b940044a858176ff0decb1f016cd1` seleccionó un chat existente; segunda corrigió el `clockMs` de lectura as-of sin alterar validaciones de Reality.
- Guardia exacta `46184966826`: **completed / SUCCESS** para `5044e9f5935259076b5851f316519c3ce4e7d5e8`; preflight del padre con permiso exact2 y RED_FIX previo.
- CI global `46184966800`: **completed / SUCCESS**, mismo SHA. Gradle principal BUILD SUCCESSFUL y emulador Android API35 con `font_scale=2.0` BUILD SUCCESSFUL. No corresponde a G15 físico.
- Validación de los **13 XML JUnit originales** (ZIP GitHub Actions artifact `15279093537`, nombre `w05-a2e-global-inventory-xml-apk`, digest ZIP `sha256:5412a93c0f729cca44160d9cde66e4efb0a5d1300f3f582edd71f16b39499320`): **67 casos únicos, 67 PASS, failures=0, errors=0, skipped=0**. Comprobación independiente de XML y unicidad además del parser de CI.
- Distribución: Generation 7+6+9+15=37; Surface 5; App JVM 3+5+8+2+1+4+1=24; Android instrumentado 1 = 67. La prueba `S4W05InventoryGlobalDevAcceptanceTest` pasa sobre el flujo real posterior a cutovers.
- APK DEV aislada: `app/build/outputs/apk/v2CoreDev/app-v2CoreDev.apk`, SHA-256 original verificado `defb9eeedd3ca9e71d7a1799e02f2e458e6fc568b1eead2d08b8a853b057209a`. El workflow verifica `ar.com.faro.alpha.v2coredev`, activity lanzable, y ausencia de INTERNET, ACCESS_NETWORK_STATE, POST_NOTIFICATIONS, SCHEDULE_EXACT_ALARM, RECEIVE_BOOT_COMPLETED y WAKE_LOCK. No habilita V2 productiva ni instalación G15.

### Límite adversarial que impide cerrar A2E global
- La prueba nueva autentica 10 compradas y 7 recibidas (3 pendientes) desde `FaroV5Household12Fbs2Snapshot` **histórico sembrado**, y realiza cutovers journaled SQL12→13→14→15 **reales**. Después ejecuta **RESERVE2, CONSUME1, CONSUME_UNDO1 y RELEASE2** con Review/Approve/Apply y receipts COMMITTED reales en SQL15. Lecturas UI intermedias, readback final, grant DENIED y pointer ABA STALE sí están probados.
- El requisito B1/B4 original de A2E pedía un **único camino compra10+recepción7 vía Apply real → cutover real → reserva/consumo/Undo/release → UI**. El origen histórico del test no cumple esa parte. La CI verde no borra este hueco; tampoco basta sumar CI históricas de compra/recepción.
- **Disposición B7 global = RED_FIX por cobertura faltante; NO PASS global.** El alcance ya ejecutado es PASS scoped DEV 67/67, pero `W05-A2E` y `W05-A2` permanecen OPEN.
- Próxima implementación mínima: dentro de la misma unidad y permiso exact2, demostrar compra manual10 y recepción7 con hosts reales `S4W05ManualPurchaseDevApplyHost` y `S4W05StockReceiveDevApplyHost` y trasladar su Reality auténtica, no un snapshot sintético, a cutover/lectura hasta SQL15. Si no se logra sin nuevas rutas, STOP y emitir delta B1–B5 + guardia + nuevo permiso específico. No reescribir suites ya certificadas.
- No añadir schema16, no duplicar stores, no copiar V4.4, no activar pagos, stock real, V2 productiva, Auto/Noche, egress ni G15. Writer CAS release obligatorio y guardia documental para este checkpoint.

## Estado
CI 67/67 + Android API35 + APK y guardia **verificados**; aceptación global **pendiente del único gap de compra/recepción Apply real**. Esta nota es evidencia B7 RED_FIX de la misma unidad, no autorización de producción.
