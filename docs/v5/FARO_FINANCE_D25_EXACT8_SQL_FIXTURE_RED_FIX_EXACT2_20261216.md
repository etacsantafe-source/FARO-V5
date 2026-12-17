# D25 exact8 — RED_FIX exact2, fixture SQL (NO READY)
16/12/2026. Unidad S4_PRODUCT_FIRST_FINANCE_D25_DASHBOARD_DEV. Código 6362d8a7f0fc1086a1aa30f2362bc8a3da66ab4b; checkpoint 7ebfcce3ed147fb1fbea6b9225f24fc04e0dfa29. Subconjunto literal del exact8/exact18 previamente autorizado. Inicio congelado.
## B7 — RED_FIX
CI 49949645921, job 153958033761, FAIL en :store:reality:test, RealityProductFinanceDashboardDevTest.oneCurrencySnapshotPaymentBudgetCursorAndCut, SQLiteException en línea 36, antes de Android. Log original consultado; artifact parcial 17069770663 (no certifica resultados ni PNG). Guardia funcional 49949646207 y de checkpoint 49949716715 SUCCESS. Home notice 49949645840 y receipt history 49949645497 SUCCESS. Reality domain owners 49949645937 FAIL por HTTP429 de Maven al resolver kotlin-gradle-plugins-bom:2.4.10, antes de tests, BLOCKED_INFRA separado; no se declara PASS. Conservar resultados históricos certificados del SHA previo. No repetir el paquete exact8.
## B1
Fuente del error contrastada: RealityStore.createFinanceAccountOpeningSchema exige CHECK(amount_minor > 0). El fixture de exact8 agrega ars-other con apertura 0 y ejecuta INSERT INTO finance_account_opening en línea 36. No es defecto de cálculo ni requiere modificar el esquema. M5/M6 pendientes.
## B2
Redistribuir las aperturas ARS del fixture (1000,0) a (900,100), conservando suma 1000, saldo agregado esperado 1100, libre 900, transferencia 40, presupuesto y corte. Mantener todas las aserciones y pruebas existentes. No tocar producción, modelos, contratos, Inicio ni UI. Workflow D25 debe reconocer el exact2 del nuevo RED_FIX con último código 6362d8a7f0fc1086a1aa30f2362bc8a3da66ab4b; conservar los tres alcances anteriores y la matriz ampliada de 32 JVM/38 Android/64 PNG. No reducir cobertura. Corregir sólo fallos confirmados; nuevas incidencias requieren disposición B7.
## B3
Alternativa elegida: corregir datos sintéticos inválidos, no cambiar la restricción SQL ni omitir transferencia. Preflight exacto, un commit funcional, CI dirigida existente; preservar evidencia original y revisar regresión histórica de impacto en SHA corregido, sin modificar workflow histórico.
## B4
Rutas literales:
- v5/store/reality/src/test/kotlin/ar/com/faro/v5/store/reality/RealityProductFinanceDashboardDevTest.kt
- .github/workflows/faro-v5-finance-d25-dashboard-android.yml
## B5
Guardia previa SUCCESS, READY independiente, exact2, preflight y guardia funcional. CI JVM y Android completas de la matriz ampliada; no inferir PASS de tests no ejecutados. Capturas claro/oscuro 100/200, hashes y B7/M5/M6 sólo tras evidencia auténtica. HTTP429 clasificado aparte; conservar política de recuperación. Inicio congelado. DEV sintético exclusivo.
