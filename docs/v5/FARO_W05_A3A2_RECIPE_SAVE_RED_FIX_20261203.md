# A3A2 · recipe.save RED_FIX acotado al classpath del hijo de prueba

## B7 — RED_FIX 4/5, no aprobado
Código `5a547dddc4610ae694ff218de7bfc541b2402708`, guardia 47216590720 SUCCESS, CI 47216591212 FAILURE, job 144647602372. Artefacto XML original 15778374717; ZIP `acd3a7d79578fc1aa3dd3178df80e341f37d2d9a00f72ada850bb6a04c74086f`, XML `0ee465ded15997f5b52ce0390a16a1a2da0dbba1397942007b30f6a5cd284a2a`: 5 tests, 1 fallo, 0 errores, 0 omitidos.
Pasaron alta/edición, recibo idempotente, rechazo antes de PREPARED y las dos regresiones de custodia. El hijo JVM del test de crash salió con 1 en lugar de 76, porque su classpath no contiene las clases principales de :maintenance: NoClassDefFoundError Sql16DevBootstrapImage$Result antes de entrar a la sesión. No se probó el corte todavía.

## Delta B5
El armador explícito del otro fixture de corte (p2HaltAtPointerEdge) incluye FileSql16DevRootLeaseOwner como ancla de las clases principales de :maintenance; el nuevo hijo sólo incluyó el objeto de prueba. Añadir dicha ancla, conservar las rutas exactas autorizadas, reeditar el nombre descriptivo del paso de CI y repetir las cinco pruebas. No desactivar el corte real ni tocar código de producto. El writer queda liberado para esperar los resultados.
