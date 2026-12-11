# FARO UX02-R1 · B7 RED_FIX3 · Kotlin test diagnostic compile
2026-12-11, ProductFirst DEV, same unit `S4_PRODUCT_FIRST_UX02_R1_FINANCE_READ_VISUAL_DEV`.
SHA exacto `911c16417f9c3db97beb37d06dc6c8211f5fbbd3` (workflow-only RED_FIX2), parent READY `00ba1c9e5d6c91868df60ac3c63a1998b3033f85`.
**B7 RED_FIX**, no certificación Android.

## B7 · Resultado original y STOP

- [CI 48797361014](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48797361014) FAILURE en `Build ProductFirst app and Android test APKs`. Preflight del READY exact1 **PASS**, compilación de APK ProductFirst **PASS**, compilación de test Kotlin **FAIL** con `CANNOT_INFER_PARAMETER_TYPE`, línea 225 de `S4UX02FinanceReadVisualAndroidTest.kt`.
- [Guardia del código 48797361119](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48797361119) SUCCESS. F01–F08, regresión P003A, emulador API35 y capturas **NOT_RUN** para este SHA. Artefacto CI 16529650317 sólo material preliminar sin XML, no APK visual certificada. Preservar los dos fallos anteriores: CI 48792721226 (8/8 timeout) y CI 48796504300 (preflight cardinalidad).
- No se modifica el código de Finance ni se atribuye una regresión financiera a este error del harness.

## B1 · Fuente exacta y localización
El test `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4UX02FinanceReadVisualAndroidTest.kt` @blob `7a92c4f3fe83e1d1366697cd341728f433057cbb` agregó en la línea 225 `rule.onAllNodesWithText("No disponible", substring = true)` bajo `runCatching` para crear diagnóstico de montaje. Ese método no está disponible como extensión en el conjunto actual de imports. Kotlin no logra inferir R; la vista y los owners no intervienen.

## B2 · Delta contra V5 vigente
El único problema reproducido en esta ejecución es compilación de test. `rule.onAllNodes(hasText(...))` ya usa el matcher Compose importado en la misma clase; no requiere Activity, otro owner, permisos o dependencia. B6 original de Finanzas permaneció en SHA `4dcdebe6` sin modificaciones desde entonces.

## B3 · Ajuste acotado
Sustituir **una única expresión** por `rule.onAllNodes(hasText("No disponible", substring = true))`, conservar `.fetchSemanticsNodes().size` y el resultado fallback; no suprimir el diagnóstico, ni ajustar flags, no relajar verificaciones. No tocar captura, workflow o vista. El blob candidato sólo presenta esa sustitución; la próxima CI debe compilar test y correr Android.

## B4 · Ruta autorizada
Solo `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4UX02FinanceReadVisualAndroidTest.kt`, una de las tres rutas originales aprobadas para UX02-R1. **NO_READY** hasta nueva guardia documental SUCCESS y READY independiente de un único archivo mediante CAS. No introducir una cuarta ruta, permisos, G15, W11, producción ni Auto/Noche.

## B5 · Cierre exigido
- Nuevo SHA con test compilado, guardia SUCCESS y preflight con parent READY1; Android API35 offline fuente 200%.
- Originales: F01–F08, P003A (regresión ya afectada), cuatro PNG legítimos y distintos y hashes, sin reusar material de SHA rojo.
- Si persiste el timeout de montaje, diagnosticar oferta/foco/destino y STOP sin atribuirlo a datos financieros sin pruebas. Si P003A también falla, evaluar riesgo con nuevo B1–B5 sin modificar Activity o owners fuera de permiso.
- Cerrar B7 sólo con XML originales y resultados reales. Cambiar el predicado de color, permisos, datos o Apply está fuera de esta reparación de harness.

## Continuidad
Bloquear el permiso anterior `paths: []`, registrar `last_code_review` RED_FIX para `911c16417f9c3db97beb37d06dc6c8211f5fbbd3`, apuntar a este informe, writer RELEASED tras el checkpoint; no declarar PASS antes de CI.
