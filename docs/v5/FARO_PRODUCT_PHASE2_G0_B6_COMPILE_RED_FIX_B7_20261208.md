# FARO V5 · Product First G0 · B7 RED_FIX documentado del primer build

Fecha: 2026-12-08. Unidad: `S4_PRODUCT_FIRST_F2_G0_ISOLATED_CHAT_HOST_DEV`.
**Código funcional auditado:** `6515d3072f1b220608c34d99a73dc05a7499d1ac`.
**Resultado: RED_FIX — compilación fallida; NO B7 PASS, NO APK aceptada, NO G15.**
Guardia protocolar de este SHA: `48113007504` SUCCESS. CI dirigida del código: `48113008347` FAILURE (no pruebas instrumentadas; XML originales G0 no generados).

## B1 — Evidencia específica
CI del SHA exacto pasó el permiso READY, los seis archivos de alcance y la preparación de Android SDK37, Java21. En `:app:compileProductFirstDevKotlin`, el compilador falló `UNRESOLVED_IMPORT` en `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFirstDevActivity.kt:6`:
`Unresolved reference 'compose'` para el import `androidx.activity.compose.setContent`.
No consta ejecución de tests G0 ni APK con manifest/certificados verificados; todos siguen NOT_RUN. Fuente: logs originales del job GitHub Actions `147642862031` / run `48113008347`, mensaje `BUILD FAILED in 2m 31s`.

## B2 — Comparación y reutilización segura
`v5/app/build.gradle.kts` tiene `implementation(libs.androidx.activity)`, NO `activity-compose`, ni Compose Material3 de forma directa en el módulo app. El módulo `v5/surface` ya compila `FaroV5SurfaceHost.install(activity)` con Compose para Chat. No trasladar imports/dependencias nuevas a todo el producto ni duplicar shell. Los lanzadores V2 históricos usan `TextView` nativo durante su fase de apertura.

## B3 — Alternativas
A. Agregar `activity-compose`, `Material3` y BOM a app: RECHAZAR por nuevo grafo de dependencias innecesario para un placeholder.
B. Usar `TextView` nativo mínimo como estado de apertura/error y luego `FaroV5SurfaceHost.install` para Compose real: **ELEGIDO**. Mantiene entrada directa a Chat tras bootstrap, sin menú DEV y sin más permisos.
C. Copiar la UI del launcher V2 como fallback: RECHAZAR, rompe producto primero.

## B4 — Corrección mínima coherente
- Modificar exclusivamente `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFirstDevActivity.kt`: sustituir imports y cuerpo de `showStatus` de Compose por `android.widget.TextView`; NO cambiar Session, SearchMode, manifests, datos ni flujos de Chat.
- Modificar exclusivamente `.github/workflows/faro-v5-product-first-g0-android.yml`: permitir una subsecuencia estricta de las seis rutas exclusivamente si el permiso padre contiene `last_code_review.result=RED_FIX` y el mismo `unit_id`; mantener lista de seis paths y preflight del padre. Si no hay RED_FIX, exigir seis exactamente. Así no permitir que la CI de corrección eluda la gate de historial.
- G0 conserva catorce tests dirigidos. Regresar a compilación y Android API35 en CI de **nuevo SHA**; no se acepta el viejo.

## B5 — Negativas y gates
- STOP si la corrección incorpora imports Compose en app, modifica otro package, manifiesto, SearchMode o cualquier ruta fuera de las seis autorizadas.
- STOP si el diff del RED_FIX incluye una ruta no autorizada, si no hay evidencia de B7 RED_FIX previa en el permiso padre o si se ejecutan tests físicos.
- No atribuir pruebas Android al run fallido. La unidad continúa **RED_FIX_PENDING**. Ningún segundo commit funcional hasta publicar este B7 RED_FIX y confirmar guardia documental SUCCESS.

## B7 — Disposición del commit `6515d307`
La auditoría posterior al primer B6 verifica el scope exacto 6/6, la guardia SUCCESS y el fallo concreto de compilación G0. **Resultado formal RED_FIX de la misma unidad**, limitado a Activity y workflow CI, sin PASS funcional, sin instalación y con writer liberado al terminar el checkpoint documental.
