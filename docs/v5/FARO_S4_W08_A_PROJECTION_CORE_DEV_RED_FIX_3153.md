# S4_W08_A_PROJECTION_CORE_DEV scoped repair

## B7
RED_FIX. Código a4e1775c36b4cf686930f5ad1c104d3f22cd195c; CI 47464621243 FAILURE; guardia 47464621130 SUCCESS. El compilador no ejecutó pruebas: el test usa ESTIMADO/SIMULADO en lugar de ESTIMATED/SIMULATED que define el tipo. Reparación sólo de nombres del test, sin cambiar aritmética.
Ruta exacta a corregir: v5/owner/finance/src/test/kotlin/ar/com/faro/v5/owner/finance/api/W08BalanceProjectionTest.kt. No se declara PASS.
