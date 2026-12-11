# FARO V5 · UX02-R1 · B7 RED_FIX1 · Android API35 y diagnóstico test-only
2026-12-11, ProductFirst DEV, unidad `S4_PRODUCT_FIRST_UX02_R1_FINANCE_READ_VISUAL_DEV`.
Código exacto: `4dcdebe6253a3c06b5eb0701c8a98ea93e19d3d3`; commit READY padre `006c3899313987b335a9ebc34408dcabcb1c7fb9`.
**B7 = RED_FIX / STOP**, no PASS ni aprobación de Finanzas.

## B7 · Resultado Android original y clasificación

- [CI 48792721226](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48792721226) para SHA exacto `4dcdebe6253a3c06b5eb0701c8a98ea93e19d3d3`: **FAILURE**. Preflight de tres rutas y compilación de APK+test PASS; la [guardia 48792721332](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48792721332) SUCCESS.
- [ZIP original 16527815911](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48792721226/artifacts/16527815911), SHA-256 `d36cf486d239cc6f8c6e8aced7d99045dcd805ab7c21d86143dbbc08147c58ef`, descargado e inspeccionado. JUnit original `TEST-test(AVD) - 15-_app-.xml` SHA-256 `daddc57b8b1aea52607cc1269ae71b1094285db89b14483ed5875311e911e404`: **0/8 PASS, 8/8 FAIL**. Los ocho terminan por `ComposeTimeoutException`, en `S4UX02FinanceReadVisualAndroidTest.finance()` línea 195, esperando `p003a-finance` después de navegar. En F04 el timeout primario alcanza los 60 s en el montaje; no se atribuye la causa exacta sin instrumentación adicional.
- La regresión `S4P003AFinanceReadAndroidTest` **NOT_RUN**, porque el primer grupo hace abortar el script. El paso de validación PNG/XML 10/10 **NOT_RUN**.
- El ZIP conserva `api.txt`, `font-scale.txt`, `airplane.txt`, `wifi.txt`, perfil APK, SHA APK y `emulator-crash.txt` vacío. Un crash buffer vacío NO prueba que no haya excepción de montaje o problema de oferta de assets; falta logcat contextual.
- Cuatro entradas PNG de aproximadamente 68–70 bytes resultan de `adb exec-out run-as` fallando al leer archivos inexistentes (texto de error, no imágenes PNG). **No representan capturas reales.** No considerar a la prueba visual cumplida.

## B1 · Evidencia nueva de V5

- Source test `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4UX02FinanceReadVisualAndroidTest.kt` @blob `a88fd7ff9ec574b87f40c06197aa0fd99a3a56b0`: `finance()` espera la vista nativa `p003a-finance`, que requiere `syntheticFinanceViewFactory` en `FaroV5SurfaceHost.install`. Todos los casos fallan en ese punto previo a sus aserciones específicas.
- Source Activity `FaroV5ProductFirstDevActivity.kt` @blob `a8fb2febd2b04920dd80105d73bf63bd6b271859`: factory Finance se publica sólo si `FaroV5ProductFinanceSyntheticRead.isOffered` para la APK DEV, y exige destino/foco/vida del host. El XML NO establece si falló el ofrecimiento, selección, montaje o alguna condición de host; registrar esa incertidumbre.
- El test tiene defecto independiente y determinista: en `capture()`, `folder.resolve("$"+"name.png")` concatena cadenas literales en Kotlin para crear siempre `$name.png`; no usa el parámetro `name`. El workflow exige cuatro PNG diferentes, por lo que tampoco habría PASS visual aun si la navegación funcionase.

## B2 · Diagnóstico diferencial

La regresión histórica P003A ya certificó Finanzas en ProductFirst DEV (2/2 API35, [CI 48379654103](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48379654103)) usando `finance()` con verificación de destino y un error diagnóstico, aunque los nuevos F01–F08 no replicaron exactamente ese chequeo. La variante UX02-R1 modificó sólo la View, el test nuevo y su workflow. No se cambió la Activity, permisos ni Finance9. **Hipótesis por distinguir:** (a) no se ofreció lectura sintética por asset/identidad; (b) el drawer cambió de destino sin montar AndroidView; (c) View/Activity no se publicó por sesión o inicialización; (d) el helper no espera adecuadamente el destino; (e) error nativo de vista no visible en crash buffer. No atribuir un bug de producto sin evidencia.

## B3 · Corrección mínima y alternativas

- **Preferida:** corregir sólo el nombre PNG con `folder.resolve("$"+"{name}.png")` en interpolación Kotlin estándar `folder.resolve("\$name.png")`; reutilizar el patrón de navegación de P003A (esperar destino semántico antes de vista nativa), enriquecer el timeout con estado READ_ONLY del montaje `financeView`, `isOffered`, estado de la pantalla/fin de sesión y texto de fallback. Capturar logcat completo en ZIP si la suite falla para identificar causalidad.
- Mantener una corrida nueva Android API35 con los ocho F01–F08 + dos P003A y cuatro PNG originales antes de PASS; conservar esta corrida RED y su ZIP.
- **Prohibido:** fabricar `p003a-finance` en test, forzar `isOffered=true`, alterar ACL, crear root falso, relajar assertions, saltar tests, autoconceder permisos o modificar `FaroV5ProductFirstDevActivity.kt` / `FaroV5SurfaceHost.kt` / Finance9 / Apply para satisfacer el harness.

## B4 · Límite literal para RED_FIX1 (misma unidad y autorización previa)

Solo DOS rutas ya incluidas en las tres autorizadas por el usuario para UX02-R1:
1. `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4UX02FinanceReadVisualAndroidTest.kt`
2. `.github/workflows/faro-v5-ux02-finance-read-visual-android.yml`

**No** modificar `FaroV5ProductFinanceReadView.kt` en este RED_FIX1, ni cuarta ruta, ni owner, ni G15/W11/producción/Auto/Noche. Esta ficha es **NO_READY**. Solicitud humana de mismo alcance previamente concedida 2026-12-11, pero B6 requiere nuevo READY documental separado tras guardia SUCCESS y nuevo CAS.

## B5 · Verificación adversarial

- Criterio de causalidad: verificar oferta de asset Finance, Activity enfocada / ProductFirst, destino semántico `Finanzas`, factory/view nativa y su tag, no un `assertTrue` sintético. Si la oferta o el montaje es falso, registrar evidencia y STOP.
- No reusar screenshots previos. Repetir F01–F08 de extremo a extremo, 2 P003A originales, 4 PNG con firmas PNG, dimensiones 1080×2340, hashes distintos; 200%/offline/API35, fallo cerrado al salir, nunca Apply real.
- Conservar `emulator-crash.txt`, añadir logcat contextual dentro de la ruta workflow existente, no exportar secretos ni datos reales (APK DEV sintética).
- Si un test vuelve a fallar, B7 RED_FIX de ese SHA y STOP antes de editar otras rutas. No certificar UX02 global con infraestructura incompleta.

## Continuidad y estado
Permiso B6 original **consumido**: `BLOCKED`, `paths=[]`, último código `4dcdebe6253a3c06b5eb0701c8a98ea93e19d3d3` `RED_FIX`. Writer debe quedar RELEASED tras publicación; guardia documental debe ser SUCCESS. Siguiente acto autorizado: emitir READY de dos rutas *sólo después* de guardia del checkpoint y writer liberado. Sin pruebas físicas ni funcionalidad externa.
