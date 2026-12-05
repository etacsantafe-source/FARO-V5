# S4_W08_A_PROJECTION_CORE_DEV scoped repair

## B7
RED_FIX. Código d5106b9cd8bf5c609ac4c1efecb901f2e6888cfa; CI 47465137718 FAILURE; guardia 47465137647 SUCCESS. Revisión de todas las referencias enum del JUnit confirma que queda una sola discrepancia: las dos referencias a PAID_CONFIRMED deben ser PAID, contrato A; las demás enum candidatas ya concuerdan. No se ejecutaron las pruebas. No cambiar aritmética.
Ruta exacta a corregir: v5/owner/finance/src/test/kotlin/ar/com/faro/v5/owner/finance/api/W08BalanceProjectionTest.kt. No se declara PASS.
