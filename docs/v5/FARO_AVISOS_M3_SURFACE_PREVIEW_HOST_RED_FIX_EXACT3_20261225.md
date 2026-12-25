# Avisos M3 segundo RED_FIX · diagnóstico de frontera de módulos · exact3
Base 8a7ed7ac87a5f65e57129332546d8a41a9d80eed, guardia 51825339903 SUCCESS, writer RELEASED 5034. Fuente 9de387d6ad35a65091b91945a46703f0293ede60, guardia 51825058205 SUCCESS; CI 51825058251.
## B7 RED_FIX
Job 160220606691 compileProductFirstDevAndroidTestKotlin, UNRESOLVED_IMPORT Box en línea8. Original ZIP17864490362 SHA256 51a926efa76e4dc2f8ebb485dba09498f40962ded79268b1ae27be7c904a14dd CRC PASS, source exacto; apk-attempt-1.log SHA256 9d5f70ebbe6808990f7dc5bb56422764e21b7409e4d75db27a2a841ebfa252ea. 6 Android NOT_RUN; sin PASS. Primer fallo setContent, se detienen reintentos de cambios de import aislados. Se auditó causa de fondo antes de nueva CI.
## B1
app/build.gradle.kts: plugins sólo com.android.application, androidTestImplementation ui-test-junit4, no activity-compose/foundation ni plugin Compose. surface/build.gradle.kts: plugin org.jetbrains.kotlin.plugin.compose, compose true, implementation UI/foundation/material3/activity-compose. SurfaceHost es frontera ya certificada: activity.setContent ejecutado ahí; app/tests llaman método ordinario. No trasladar composición a app/test ni introducir dependencias.
## B2
Preview host local en ruta FaroV5AvisosSurface.kt (ya autorizada M3 exact4), método ordinario invocable sólo desde test explícito, package ProductFirst DEV exacto + debuggable + main thread; monta únicamente preview sintético con estado mutable encapsulado en Surface y safeDrawingPadding. Devuelve handle ordinario para cambiar preview en el test de revocación; ningún readPort, grant, owner o llamada desde launcher. App androidTest elimina TODOS los imports de runtime/foundation/activity-compose/ComposeView y llamadas composables, conserva sólo API UI Test/graphics previamente compilada. No cambio de pantalla normal, shell, legacy, diseño ni lógica de seguridad. No tocar Gradle ni dependencias.
## B3
Reutilizar patrón existente FaroV5SurfaceHost.install (Surface compila Compose y test invoca host). Android official Compose interop https://developer.android.com/develop/ui/compose/migrate/interoperability-apis/compose-in-views. Comparar lista de imports contra S4ObjectiveM3ProductAndroidTest y M5 certificados. El host dedicado no representa autoridad ni fuente auténtica.
## B4 exact3
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5AvisosSurface.kt
- v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4AvisosM3ProductAndroidTest.kt
- .github/workflows/faro-v5-product-first-avisos-m3-android.yml
Subset explícito M3 exact4 de Sentinel_6ce987472e10819187ffe2b9bd90a5ea, misma unidad, no ampliar rutas. Guardia y READY separado.
## B5
Reejecutar 6 originales planificados, mismos 20 PNG, prioridad/capturas/filtros/denegación/revocar/fuente y navegación real del launcher, sin rebajar criterios. Sandbox exacto y preview sintético en Surface, nunca grant. Scope CI exact3 RED_FIX, baseline fuente roja; verificar alcance real de ambos scripts y local gate. Si queda fallo, distinguir causa y no repetir sin evidencia. No APIs pagas ni producción/W11/G15.
