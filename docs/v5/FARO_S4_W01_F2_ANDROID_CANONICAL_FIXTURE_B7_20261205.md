# W01 F2 Android · fixture canónico y selección dirigida B7
Unidad S4_W01_F2_ANDROID_CANONICAL_FIXTURE_SCOPE_DEV. Corrección DEV test/CI; no cambio funcional de producto.

## B6 — Delta exacto
En intento 2 de 47470859503, Android llegó a ejecutar y falló en la raíz no canónica del fixture W01, no por HTTP 429. El workflow de W01 ejecutaba ambas pruebas de una clase compartida aunque verificaba una sola. Se usó el padre no-backup con `toRealPath` como en la Activity y el fixture W08, y se seleccionó el método W01 en AndroidJUnitRunner. Guardias delta 47476878860 y READY 47476992258 SUCCESS; preflight exact2 PASS. Código/CI `b0ff2a409d3e66fcd1615f122064e0790151943d`, writer RELEASED época 3190 antes de esperar CI. Dos rutas, sin cambios a código principal, validación raíz, permisos ni W08.

## B7 — PASS en Android API35
- CI dirigida 47477115946 SUCCESS con guardia 47477115976 SUCCESS en el mismo SHA. Regresión Home/notice 47477115956 SUCCESS; W08-C histórico omitido deliberadamente por su gate de unidad, no reabierto.
- Artefacto original 15915271246 descargado y cotejado con GitHub por digest. ZIP SHA-256 `f61acfb47e6d68eab0fa4172f3219a3a64e3e267c5123579e484114d96090f94`; XML SHA-256 `9eba62eb0cac78cbf58e02a15c147490efef00cd7754a7070555869051ef7a23`; 1/1, 0 errores/fallos/omitidas. Método `nativeFinanceRecordsAccountsMovementTransferAndBudgetAndReopensReceipts`. El escenario comprueba descarte, altas, ingreso, transferencia, límite y presupuesto, deuda, cuota, pago parcial y recibos al reabrir; conserva fuente 200% y aislamiento DEV.
- Se levanta **este bloqueo W01 de instrumentación**; no se certifica toda S4. W09 continúa por montaje real W03 en el paquete separado; W10/W11 siguen pendientes. Moto G15 físico, TalkBack hablado y H4 administrativo no ejecutados. V2/SQL16 productivos, pagos, stock real y Auto/Noche siguen OFF.
