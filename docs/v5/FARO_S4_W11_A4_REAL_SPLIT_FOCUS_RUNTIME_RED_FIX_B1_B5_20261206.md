# W11 A4 · Revocación real al perder top-resumed en split-screen
Unidad S4_W11_A4_TEST_DISCOVERY_AND_SPLIT_PROBE_DEV, ampliación exacta RED_FIX por fallo runtime probado. Sin pruebas ni intervención del Moto G15.

## B7 — Resultado del intento anterior: RED_FIX
Código `91ea7ccd172f40005614cd8f9a9168133bfa47b2`, guardia 47605806312 SUCCESS. Job split 145944089296 en CI 47605806251 FAILURE. [Original 15969221950](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47605806251/artifacts/15969221950) descargado y revisado; ZIP SHA256 e27e6a4819e3437bb8f395e55f79fbbe98b69c3fddace846605f6a1884b0fd5e, JUnit 5366361b4432df91879373718580aee35daf7bfc38ed6a35183c6b696d6be300, jerarquía post-focus c13032d7973a5f1eced09bc2412ac2ef42f2c94ff6b41ee11135e3c85eec526f. El job de discovery es evidencia separada; no convertir esta CI parcial en PASS.
Dos tasks Android API35 visibles y `mode=multi-window` en el mismo display; top-resumed efectivo cambió FARO → Settings → FARO, mismo PID. La autorización de leer recibo Objetivos quedó activa al retornar sin gesto: botón habilitado y pulsable en el XML. Sin acción sobre datos reales ni demostración de efectos productivos. HIGH para la garantía de autoridad de W11 DEV, impide READY_FOR_G15. No fue resize ni HOME. La primera APK A2 coexistente queda como evidencia histórica, no entrega.

## B1 — Delta exacto
La consulta sintética se revoca al ON_PAUSE/ON_DESTROY; Android multi-resume no provoca esos eventos sobre la app visible al mover top-resumed. Camino directo observado en Objetivos, mismo patrón en las otras Review y fuentes sintéticas. No confundir hallazgos no reproducidos de otros módulos con cuatro fallas ejecutadas. Ya verificadas independencia de UID, rutas y W09/W10 en los alcances previos.

## B2 — Reutilización
Mantener cinco stores, grants por owner, identidad de raíz/recibo, pin, generación, side effects y Recovery. No tocar SQL16 ni contratos de Runtime. Reusar precauciones existentes de lifecycle y invalidación de serial/grant; aplicar señal adicional Android al perder top-resumed a superficies sintéticas, no bloquear al entrar teclado que no cambie top-resumed, no ampliar permisos en apply y dejar las demás variantes/productivo intactos. Las certificaciones previas son históricas; por cambio runtime de W09/W10 se revalida regresión dirigida sobre el nuevo binario exacto.

## B3 — Investigación y decisión
[Multi-window y multi-resume de Android](https://developer.android.com/develop/adaptive-apps/guides/support-multi-window-mode), [Activity onTopResumedActivityChanged](https://developer.android.com/reference/android/app/Activity#onTopResumedActivityChanged(boolean)) y [WMShell split AOSP API35](https://android.googlesource.com/platform/frameworks/base/+/android15-release/libs/WindowManager/Shell/src/com/android/wm/shell/splitscreen/SplitScreenShellCommandHandler.java). No esperar a ON_PAUSE (no llega), no usar sólo onWindowFocusChanged (IME/dialog pueden quitar foco de ventana sin cambiar top-resumed), no simular por resize o timer. Señal atómica de actividad en top-resumed y revocación sincrónica al perderla, con listener por control y limpieza en detach/destroy.

## B4 — Scope y aceptación
Rutas literales:
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevActivity.kt`
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W09Sql16NativeRadarReadConsent.kt`
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W09Sql16SyntheticRadar.kt`
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W10SyntheticFinanceBudgetReviewControls.kt`
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W10SyntheticMatterReviewControls.kt`
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W10SyntheticObjectiveReviewControls.kt`
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W10SyntheticRecipeReviewControls.kt`
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W10SyntheticFinanceView.kt`
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W10SyntheticKitchenView.kt`
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W10SyntheticObjectiveView.kt`
- `scripts/v5/test_w11_a3_exact_artifact_ui_restart.py`
- `.github/workflows/faro-v5-w11-a4-runtime-focus-red-fix-android.yml`
Read/Write fences y trabajo async consultan liveness existente más nueva señal atómica. Al pasar de top=true a false, cancelar/redactar y cambiar serial/grant; el regreso true no reabre, requiere gesto nuevo. Aplicar en cuatro controles W10, proyecciones y consentimiento/tokens W09. No ampliar el alcance una vez que un gesto confirma.
Nueva CI compila el mismo ID coexistente, dos builds con insumos y signer fijos, manifiesto/firma/identidad/ABI sin cambios de alcance, Q cuatro receipts independiente sobre SHA exacto y XML original. Nuevo job con el **mismo APK descargado de esa CI** y SHA verificado: real split foco antes/después, force-stop/restart y recuperación cuatro, Home/teclado. El SHA esperado puede suministrarse sólo por metadata de CI del binario ya construido/identificado y además comprobarse tras adb pull; no debe derivarse de lo que el emulador reporte. Validar que el test de split que observó FAIL corra y PASS real; no aceptar skip en esta corrección. No iniciar plan físico ni declarar W11 GLOBAL.

## B5 — Adversarial
NO-GO si UI sigue autorizada, si IO acepta predicado tras perder top, si recuperar top revive un grant viejo, si no vuelve a funcionar tras una nueva autorización, si falla algún regresión dirigida, si el APK no es exacto/reproducible con mismos inputs o si el cambio toca otros permisos. No simular PASS ni reemplazar split observado por un skip. Si CI rojo corregir sólo causa demostrada. READY nuevo literal con guardia, preflight y writer; no reutilizar autorización exact5. A5 sólo después de evidencia, guardia final y writer liberado.
