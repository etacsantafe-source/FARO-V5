# P0-02B · RED_FIX de aceptación Android

## B7

**RED_FIX / NOT PASS**. Código `45bfdaff657ec967cd8519eb098468f577ab3984`, guardia 48329668411 SUCCESS. CI API35 48329669137, job 148394324103: 1/2. ZIP original 16299451184 SHA-256 `dfbb141a59a78405994f7cd3791d3fa12d4325f963013590a9f50657cc7c8aa4`, XML `17c34e1e95c198d3ec0391f009af7c9900deedfd34f357181f98b351b7d55514`. Compilar, exportar imagen y comprobar APK/digest pasó. Denegación directa Chat/Asuntos/falta de foreground pasó. El recorrido material no comenzó: `mounted→chat→line 44` agotó 60 s sin menú, antes del gesto de Inicio.

La otra prueba, ejecutada inmediatamente antes, termina tras seis verificaciones directas del puerto sin esperar la apertura asíncrona del Workspace iniciada por la regla Activity. El ciclo de vida del Activity llega a cerrar en paralelo al worker; no asumir que el lease compartido entre dos ActivityScenario ya se liberó al cerrar el primero. Hipótesis de arnés, no prueba de fallo del lector SQL16. Esperar montaje real también en la prueba de denegación, reconocer primero CTA o portada y archivar diagnóstico de Android filtrado en caso rojo. Ejecutar el mismo SHA siguiente con fuente del emulador al 200 %, validar configuración y hash APK. No modificar producto, no agregar permisos ni reutilizar la CI roja como PASS. Sólo test y su workflow, dos de las diez rutas aprobadas.
