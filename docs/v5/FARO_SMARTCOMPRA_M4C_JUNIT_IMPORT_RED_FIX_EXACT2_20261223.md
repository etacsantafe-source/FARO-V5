# M4C RED_FIX exact2 import JUnit
Base 51c93921c4887e7d370bf5756bc9cc2c00c41294, guardia51462830835 SUCCESS, writer RELEASED4665, fuente 8f61b5a16f45711eeb308f4c7887d1c19a3e9adb, CI51462756147 FAILURE job159031974908, ZIP17718440214. Autorización humana original exact11 Sentinel_61af5dc048b0819194921eba36a74a77.
## B1
Compilación main PASS, :maintenance:compileTestKotlin falla unresolved reference assertNotNull línea4977 de nueva prueba M4C. VM/JVM test execution y Android NOT_RUN, no falla del producto observada.
## B2
Test importa individualmente org.junit.jupiter.api.Assertions.assertEquals/assertNull/otros, faltó assertNotNull en los dos usos de prueba adversarial de integridad. Sin cambio de oráculo, agregar el import explícito de misma biblioteca JUnit5. Firma W09 anterior ya corregida, no repetir ese cambio.
## B3
Reusar JUnit Jupiter Assertions existente (https://docs.junit.org/current/api/org.junit.jupiter.api/org/junit/jupiter/api/Assertions.html). No cambiar a assert laxo ni suprimir prueba. No nuevas deps ni permisos.
## B4
RED_FIX exact2, misma unidad:
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- .github/workflows/faro-v5-product-first-smartcompra-m4c-comparison-android.yml
Sólo import y preflight exact2 anclado a source 8f61b5a16f45711eeb308f4c7887d1c19a3e9adb; matriz 4 JVM + 8 Android sin reducción. Sin rutas nuevas ni cambios de app/owners/guardia.
## B5
Comprobar nombres/imports existentes, dos usos assertNotNull y fixture de daño in-place, parse workflow y gate local; CI completa porque no hubo casos ejecutados. Mantener logs rojos.
## B7
RED_FIX compilación, 0/12 NOT_RUN. No PASS.
