# W11-A3 delta — reinicio de proceso y permisos en APK exacta
Unidad S4_W11_A3_EXACT_ARTIFACT_FOUR_OWNER_RESTART_DEV. No tocar G15 ni código productivo.

## B1 — Estado y evidencia diferencial
Checkpoint `356ba95382d55a0d686d033a6492548f9a1cf27f`. W11 candidato anterior hizo API35 cold y PID nuevo sin recibos. W11 coexistente 4dd237a6, CI 47601708229, JUnit original 15966509898, APK 15967043896. 1/1 PASS de cuatro operaciones reales, fuente200/rotación/recreación, más coexistencia y UID/raíces distintas. APK descargada SHA256 `a219cd62c64a61476d03151a189f69d40169c1edfd883315dc89f96d130ff4af`. La recreación de Activity no demuestra muerte y recuperación del proceso con efectos durables. UNKNOWN mantiene evidencia JVM W10L/M3/N3/P1 en sus scopes originales; no convertir force-stop entre operaciones en evidencia Android de crash durante COMMIT.

## B2 — Reutilizar sin repetir certificaciones por rutina
Reutilizar la misma APK ya examinada, no volver a firmarla ni compilarla. Preservar app/owners, SQL16, CI W10/W11-A2 y firmas. Las nuevas operaciones sintéticas son preparación necesaria del caso de persistencia; no contarlas como nuevas capacidades. Usar nombres reales de UI y enrolamientos W09/W10 independientes. No tocar V4.4, app anterior, teléfono ni usuarios reales.

## B3 — Alternativas y referencias
[UI Automator contra app/sistema](https://developer.android.com/training/testing/other-components/ui-automator-legacy), [ADB](https://developer.android.com/tools/adb), [lifecycle](https://developer.android.com/guide/components/activities/activity-lifecycle), [ventanas con multi-resume](https://developer.android.com/develop/adaptive-apps/guides/support-multi-window-mode), [JUnit original de pytest](https://docs.pytest.org/en/stable/how-to/output.html). La instrumentación firmada por nuevo runner no debe usarse para sustituir el binario exacto de otro signer. Elegir controlador externo al proceso, vía UI Automator/ADB de emulador y runner de tests con JUnit original, conservando también XML crudos de jerarquías.

## B4 — Alcance exacto y matriz
Rutas literales:
- `.github/workflows/faro-v5-w11-a3-exact-artifact-restart-android.yml`
- `scripts/v5/test_w11_a3_exact_artifact_ui_restart.py`

CI sólo API35 con fixture sintético, ambas redes deshabilitadas, package `ar.com.faro.alpha.w11g15dev` limpio. Descargar artefacto exacto, validar SHA256 de bytes y readback de base.apk. Persistencia: provisionar los dos roots con gestos nativos y validar denegación inicial; ejecutar una vez los cuatro Review/Approve/Apply legítimos, observar los recibos distintos y ejecutar force-stop verificando ausencia del PID y PID diferente. Reiniciar sin limpiar la app, autorizar consultas frescas y recuperar exactamente mismos recibos sin duplicar. Cotejar ids/attempts COMMITTED y ausencia de efectos no permitidos mediante copia sólo lectura de Reality/WAL del sandbox sintético y ventana quiescente (run-as mismo package, no modificar originales). Puntero/sello/generación sólo de la instalación, no bootstrap ni autoridad desde el test; fallback fail closed si no se puede identificar la generación auténtica declarada por el fixture y el puntero.
Probar Home y retorno en mismo PID para revocación de grants, teclado de Chat y salida, fuente medida 100/200 con UI jerárquica original, tamaños compactos/rotación no confundidos con split-screen. Si multitarea real resulta inestable/no disponible en el emu, dejar NOT_RUN_EXPLAINED y prueba física explícita. En este paquete buscar exposición al perder el control antes de proponer cualquier reparación de lifecycle. Originales JUnit del runner y layout XML, snapshot sólo de contadores/huellas sintéticos, sin subir DB privadas ni datos de teléfono.

## B5 — Comprobaciones adversariales
GO condicionado a preauditoría/guardia, READY separado literal exact2, preflight y writer. No aceptar otro binario, otro package, texto sólo visible de otra ventana, revocación que reaparezca por volver sin gesto, comprobación de PID por Activity recreate ni datos leídos desde otro UID. Sin manipular recetas/DB directamente para fabricar recibos o UNKNOWN. Los únicos cambios son harness y CI. Falle → conservar evidencia real y corregir bajo RED_FIX o unidad runtime propia; no reportar PASS parcial como READY_FOR_G15. A4/A5 pendientes, campaña física y W11 GLOBAL/S4 reservados.
