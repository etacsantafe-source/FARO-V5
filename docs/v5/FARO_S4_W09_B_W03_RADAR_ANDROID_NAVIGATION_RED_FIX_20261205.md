# W09-B · Android Radar RED_FIX: navegación por el control real existente
Unidad S4_W09_B_W03_RADAR_FOREGROUND_SURFACES_DEV · SHA revisado `410ad84e7b79ab53ef651c820f37dc8a24b9ccc5`. No se modifica la app funcional en la corrección.

## B1 — Evidencia
CI 47478579078 (Android API35, fuente 200%) compiló y corrió el JUnit real. Se agotó la espera en `openRadarShellRoot("Chat")` (test líneas 203/222); por el orden de las aserciones, ya habían pasado Matter elegido, cobertura 1/1, Inicio con vencimiento y cobertura 1/6. Chat/traza/limpieza del nuevo caso todavía NO verificados. Guardia 47478579113, compilación/manifest W03-E 47478579083, navegación 47478579180, W02-E 47478579099 y Home 47478579069 SUCCESS.

## B2 — Reutilización
El drawer excluye explícitamente `CHAT` de `faroV5PrimaryDrawerRoots`, sin redundancia; ya existe `Volver al Chat` en el inicio nativo de Asuntos, pasando por `FaroV5SurfaceHost` y preservando conversación y root. La prueba buscaba un ítem que el diseño actual no tiene. No volver a agregar una raíz ni cambiar el producto V4.4 o W03.

## B3 — Alternativas
ADAPTAR el camino canónico visible ya certificado: Inicio → menú Asuntos → Volver al Chat. La documentación primaria de Compose test (https://developer.android.com/develop/ui/compose/testing) describe consulta semántica; conservar exactitud, no saltar a APIs privadas ni seleccionar nodos ambiguos. Rechazar simular crecimiento del timeout, crear un Chat nuevo o agregar una ruta productiva sólo al test.

## B4 — Unificación
Única ruta test `v5/app/src/w03AndroidTest/kotlin/ar/com/faro/v5/app/S4W03MattersAndroidTest.kt`. Sustituir el segundo intento de navegación por `openMatters()` y `click("Volver al Chat")`. Conservar todas las validaciones ya ejecutadas, más consulta y traza en Chat, pausa y ausencia de datos anteriores. Verificar CI API35, XML original, identidad de APK y guardia en SHA nuevo.

## B5 — Negativas y puerta
No mover ni deshabilitar aserciones, no escribir código productivo, no cambiar accesos ni la restauración de nav. B5 GO sólo para delta exact1 tras guardia y READY separados. Mantener W09-B RED_FIX hasta XML auténtico verde; W10/W11 todavía no autorizados.

## B7 — RED_FIX real y separaciones de CI
Run 47478579078 FAILURE. No se usa compilación verde como PASS de Android. W05 stock 47478579077 era gate histórico exact8 incompatible y no llegó a JUnit. G4 47478579051 falló en JVM por OOM, no se ejecutó regresión. Dos checks amplios de S3 quedan abiertos para integración: 47478579071 (X09, la UI aún mostraba confirmar inmediatamente después de que la base registró APPROVED; revisar sincronización antes de atribuir a Radar) y 47478579110 (Integrated, mismo NoSuchElementException ya observado antes de W09 en 47237090264, misma prueba y línea). Son fallos observados, no PASS ni bloqueo para investigar Asuntos independientemente. No tocar Work/Codex, branches protegidas, prod ni H4.
