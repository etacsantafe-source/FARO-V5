# FARO V5 W05-A3A1B · RED_FIX de import de fixture

## B7 — RED_FIX

SHA `385123f22ce3aa67f7c357856860c8a551b99d47`, guardia 46196833968 SUCCESS. CI dirigida 46196834001 FAILURE en `:store:generation:compileTestKotlin`. Job 141139842411, diagnóstico UNRESOLVED_REFERENCE de `GenerationStoreFiles` en `FaroV5Household16Fbs2CodecTest.kt:178`. Compilación principal completada. Gradle no generó XML y A3A1B no queda certificado.

El delta B1–B5 se reduce a importar `ar.com.faro.v5.maintenance.GenerationStoreFiles` en el fixture de pruebas. Sin cambios de codec, crypto, SQL16 ni alcance funcional. Se conserva el READY exact4 para la misma unidad; el workflow admite un subconjunto no vacío para RED_FIX. Verificar guardia documental antes del nuevo B6.

Workflows históricos 46196833890, 46196833899, 46196833902, 46196833924 y 46196833933 fallaron sus propios preflights de unidad antigua por `paths` compartidos. No llegaron a Gradle. La CI relevante también falló por la causa específica arriba indicada. No avanzar A3A1C sin B7 PASS propio.
