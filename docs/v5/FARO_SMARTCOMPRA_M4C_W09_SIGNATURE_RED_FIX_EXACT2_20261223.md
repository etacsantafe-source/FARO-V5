# M4C RED_FIX exact2 compatibilidad firma W09
Base e8789ab55c0edac64f03a0760e34a86d89b51ef0, guardia51461077217 SUCCESS, fuente be02b3b214d7f6d2426a91e9a27238b69d3f42ce, CI51460986059 FAILURE, job159025991149, ZIP17715259280. Writer RELEASED4659. Subset de autorización humana exact11 Sentinel_61af5dc048b0819194921eba36a74a77.
## B1
Compilación Kotlin main terminó; :maintenance:compileTestKotlin error ARGUMENT_TYPE_MISMATCH línea4156, lambda () -> Long vinculada al nuevo último parámetro Long?. 4 JVM y 8 Android NOT_RUN. Maven 429 anterior no es este rojo.
## B2
observePinnedSelectedCommerceDevOnly W09 tiene llamadas con trailing lambda now. M4C agregó comparisonAsOf después de now, rompiendo esa sintaxis. El cambio necesario es mantener la firma original, sin tocar tests anteriores ni alterar semántica.
## B3
Kotlin trailing lambda https://kotlinlang.org/docs/lambdas.html#passing-trailing-lambdas: corresponde al último parámetro. Preservar wrapper exacto original con now al final y delegar a método privado para M4C con parámetro explícito; no editar pruebas certificadas para adaptarlas, no alterar owner gate ni controles.
## B4
Misma unidad, RED_FIX exact2:
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt
- .github/workflows/faro-v5-product-first-smartcompra-m4c-comparison-android.yml
Wrapper original llama implementación privada con comparisonAsOf null; batch M4C llama privada con asOf; W09 invoca wrapper. CI acepta exact2 sólo mismo RED_FIX anclado a fuente be02b3b214d7f6d2426a91e9a27238b69d3f42ce, mantener matriz 4 JVM+8 Android y mismas pruebas. No modificar contratos de identidad ni new roots ni permisos, sin main/V4.4/G15/producción.
## B5
Revisar todos callers W09 y nueva llamada M4C, comprobar firma antigua y compilación tests; seis llamadas trailing originales deben conservarse. Ejecutar CI original completa, no existe resultado ejecutado de la fuente M4C. Conservar XML/log rojos.
## B7
RED_FIX por compilación, 0/12 NOT_RUN. No PASS; guardia y READY separado antes de código.
