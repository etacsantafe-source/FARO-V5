# W07-D3C RED_FIX 2 · Compatibilidad del owner Finance
## B1
CI 47452152526 compila Reality pero falla compileTestKotlin, FinancePolicyOwnerTest.kt:141 (quarantine no suministrado). El signatario D2 del owner Finance dejó Boolean después del callback de cuarentena. Las pruebas dirigidas NOT_RUN.
## B2
Mantener exactamente el constructor W06 para el modo cash y preservar el constructor explícito de modo financiado; no editar pruebas legacy, V4.4 ni cambiar grants.
## B3
Kotlin https://kotlinlang.org/docs/functions.html#passing-trailing-lambdas: conservar una sobrecarga de aridad exacta con callback final; evitar la sobrecarga ambigua quitando el default del constructor de ocho argumentos. No cambiar el cuerpo ni relajar la política.
## B4
Agregar sólo v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16FinancePolicyOwner.kt al READY exact10 de esta misma unidad RED_FIX. El constructor legacy delega explícitamente financedMode=false, el nuevo conserva su Boolean explícito. Ajustar sólo conteo exacto del workflow D3C. No agregar permisos funcionales.
## B5
GO acotado a compatibilidad y conteo. Reejecutar CI dirigida con los cinco XML originales, si sigue rojo no declarar B7.
## B7
RED_FIX SHA c1d4b948f1672f31fa3aa1b3e9904e6072657462, CI 47452152526 FAILURE, pruebas NOT_RUN. Sin PASS.
Guardia código 47452152716 SUCCESS.
