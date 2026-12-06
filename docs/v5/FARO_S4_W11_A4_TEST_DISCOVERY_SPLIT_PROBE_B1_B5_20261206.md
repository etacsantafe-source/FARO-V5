# W11-A4 H1 / A3S — aislar descubrimiento de pruebas y verificar foco en split-screen
Unidad S4_W11_A4_TEST_DISCOVERY_AND_SPLIT_PROBE_DEV. Carril de pruebas DEV solamente. Moto G15 NOT_RUN_PHYSICAL.

## B1 — Base y hallazgos independientes
Checkpoint `c7b310779f34b6f9d98cb5e52e1cc058c9300578`. APK congelada 15967043896 SHA a219cd62c64a61476d03151a189f69d40169c1edfd883315dc89f96d130ff4af, A2 y A3 reales ya cotejados. Revisión independiente de W11: sin CRITICAL/HIGH demostrado de aislamiento entre instalaciones. **H1 LOW entrega / MEDIUM calidad de suite:** clase S4W11CompanionDeliveryAndroidTest exige package W11 y hash runner, pero su ubicación en w05AndroidTest hace que una suite unfiltered de V2 original la descubra sin esa precondición. Los workflows dirigidos usan filtro; no se observó regresión funcional de app. **H2 MEDIUM hipótesis a comprobar:** consentimiento W09 cierra en ON_PAUSE/ON_DESTROY y W10 usa estado RESUMED. HOME pasó, pero Android permite multi-resume, por lo que no demuestra revocación al perder top-resumed dentro de una ventana que sigue visible. Sin declarar fallo ni PASS antes de ejecución.
La revisión rehasheó el original de proceso 15968083590 y constató cuatro referencias distintas; los contadores no sustituyen comparación integral de filas. No se modifica autoridad del APK en este paquete.

## B2 — Reutilización y separación
Mover la clase W11 a fuente de test propia, añadida sólo cuando el build está en carril w11G15Companion + faroW05AndroidTest. W05 y todos los filtros existentes conservan sus pruebas. Probar descubrimiento efectivo: compilar el APK de test con ambos carriles y demostrar que clase está ausente en baseline y presente en companion. No repetir pruebas certificadas de W05, W10, A2 ni force-stop/teclado. En job separado de emulador usar la APK de **aplicación** congelada A2, sin rehacerla ni parecer que el test APK es el deliverable.

## B3 — Evidencia y alternativas
[Android soporte multi-ventana y multi-resume](https://developer.android.com/develop/adaptive-apps/guides/support-multi-window-mode), [Lifecycle top-resumed](https://developer.android.com/reference/android/app/Activity#onTopResumedActivityChanged(boolean)), [configuración de tests](https://developer.android.com/studio/test/advanced-test-setup). AOSP Android 15 expone comandos `moveToSideStage` y `exitSplitScreen`: https://android.googlesource.com/platform/frameworks/base/+/android15-release/libs/WindowManager/Shell/src/com/android/wm/shell/splitscreen/SplitScreenShellCommandHandler.java . Preferir prueba real de dos ventanas, no cambiar densidad ni simular mode. Limitar shell a emulador API35 descartable; ningún ADB sobre dispositivo físico.

## B4 — Scope exacto
- `v5/app/build.gradle.kts`
- `v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/S4W11CompanionDeliveryAndroidTest.kt`
- `v5/app/src/w11CompanionAndroidTest/kotlin/ar/com/faro/v5/app/S4W11CompanionDeliveryAndroidTest.kt`
- `scripts/v5/test_w11_a4_exact_artifact_split_focus.py`
- `.github/workflows/faro-v5-w11-a4-exact-split-and-test-isolation.yml`
Negativo de test discovery: la clase W11 no debe estar ni por dex descriptor en test APK del package baseline. Positivo: companion sí tiene la clase y su test manifest target companion. Mantener APK A2 exacta: job de split instala binario SHA conocido y usa fixtures originales. Configurar dos ventanas con Settings inocuo y FARO; comprobar por dumps Android que las dos tareas tienen mode multi-window y alternancia de topResumed mientras FARO sigue visible; si SO no permite demostrarlo, retener prueba cruda y marcar NOT_RUN_EXPLAINED, nunca llamar PASS. Con FARO top autorizar consulta sintética de Objetivos. Mover foco a Settings y retornar sin gesto nuevo de permisos. Revocación debe demostrarse con botón de autorización disponible y lectura no disponible. Si queda vivo el grant en condición real, conservar XML y NO-GO para READY hasta RED_FIX. No ejercer Apply ni abrir datos ajenos.

## B5 — Gates adversariales
READY sólo después de guardia documental, exact5 con rutas de movimiento incluidas, preflight y CAS. No aceptar reportes verdes sin ausencia/presencia demostrada de la clase y test target correcto. No ejecutar campañas antiguas, app productiva, Moto G15 ni otras instalaciones. Split no soportado/automatizable sólo se consigna con evidencia y se deriva a checklist físico sin inventar aprobación. Con split observado y FAIL, exige corrección autorizada de lifecycle con regreso al flujo B1–B7 y evidencias. A5 no antes de resolver los hallazgos o delimitar de manera verificable lo reservado físicamente.
