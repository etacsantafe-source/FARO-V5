# W07-D3C RED_FIX · Compatibilidad del constructor
## B1
CI 47451366757: código y guardia verificados; compileTestKotlin de :store:reality se detuvo antes de correr pruebas. El constructor añadido por D2 ubicó el Boolean financedMode después de quarantine; las fixtures W06 con lambda trailing no compilan. Se reproduce leyendo la firma y sus llamadas en AtomicCoreTest y ReviewedApplyTest.
## B2
Preservar la convención anterior de callback final (W06) y la llamada nombrada de D2. No editar V4.4 ni reabrir certificaciones operativas.
## B3
Adaptar la forma exacta del constructor manteniendo el parámetro del modo opcional; documenta compatibilidad Kotlin de argumentos nombrados/lambda final: https://kotlinlang.org/docs/functions.html#passing-trailing-lambdas. No cambiar la lógica, no quitar la fixture ni silenciar fallos.
## B4
Mover financedMode antes de quarantine en v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16AtomicAdmission.kt y modificar el workflow D3C para aceptar el READY exact9 de reparación. El cuerpo y llamadas de producción nombradas permanecen semánticamente iguales.
## B5
GO acotado a la firma y el conteo del workflow, bajo el mismo unit-id RED_FIX. Probar compilación :store:reality y los cinco casos SQLite dirigidos de D3C. Sin ampliar el alcance funcional.
## B7
RED_FIX del código b7330b17889c97436d85e43ad1928037507974e0, CI 47451366757 FAILURE, pruebas NOT_RUN. No PASS.
Guardia código 47451366713 SUCCESS.
