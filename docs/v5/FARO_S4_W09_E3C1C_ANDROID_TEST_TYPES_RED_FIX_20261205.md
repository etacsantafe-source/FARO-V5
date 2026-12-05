# W09 E3C1C · RED_FIX del tipo del valor leído en androidTest
Unidad S4_W09_E3C1C_NATIVE_TO_SQL16_READ_FENCE_DEV. No cambia runtime ni reduce aserciones.

## B7 — RED_FIX
SHA 60f86f43e335679e173578de83cce0efe6a32c59, guardia 47503198323. CI 47503198458 generó fixture y ejecutó Gradle hasta compileV2CoreDevAndroidTestKotlin, FAIL CANNOT_INFER_PARAMETER_TYPE en S4W09Sql16OwnerBatchAndroidTest.kt:245, cadena genérica de checkNotNull sobre un Result visible sólo por la ruta de tests. No se ejecutó JUnit, sin XML ni app probada. No clasificar como error de infraestructura o B7.

## B1
Aislar el tipo concreto W08BalanceProjection.Result y Long no nullable en el helper de aserción del test. En este archivo la app e historial ya usan esa API y éste es un error de inferencia de la compilación real en el test Kotlin. La comparación debe seguir dando 500 para cada lectura permitida y fallar si el valor es nulo.

## B2
Reusar clase resultado W08 y comprobación de caso real E3C1A; no cambiar fixture, source, allowance del host ni actor de app. W09E3C1B permanece certificado en el SHA original.

## B3
Preferir declaraciones explícitas de tipos en test antes que relajar visibilidad de las APIs de mantenimiento/scope o borrar la aserción. Android app sandbox/SQLite de C1C sin delta. No corregir otra ruta ni alterar reportes.

## B4 — Ruta exacta
- v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/S4W09Sql16OwnerBatchAndroidTest.kt

Los enteros/valores se extraen con helper tipado, mismo AND temporal/control separado. Repetir los dos casos exactos C1B/C1C API35 del workflow. XML original con 2/2 para certificar este delta. No cambiar código de aplicación ni guardia.

## B5
GO RED_FIX exact1 tras guardia, READY separado y preflight; no B7 hasta CI y XML original. Shell Inicio/Chat, W09 global, W10/W11 y productivo pendientes.
