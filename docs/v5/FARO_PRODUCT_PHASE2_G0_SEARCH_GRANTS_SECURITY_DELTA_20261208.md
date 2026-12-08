# FARO V5 · Fase 2 G0 · B5 diferencial de seguridad: grants implícitos de búsqueda
Fecha 2026-12-08 (Argentina). Unidad documental `S4_PRODUCT_FIRST_F2_G0_SEARCH_GRANTS_ADVERSARIAL_DELTA_20261208`. Baseline `077a18e0b2ccae13c8263ab463a58d9bad440087`.
**Estado: DELTA_B1_B5_DOCUMENTED_NO_READY**. NO B6, NO prueba nueva, NO permiso, NO G15. Este delta CORRIGE la propuesta de sólo cinco rutas del documento G0 original, que se conserva como antecedente.

## B1 — Hallazgo reproducible por inspección estática HEAD
- En `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevAuthority.kt` blob `d04979dbfa1b306d6cb738cfeb2796ae35186ff9`, `openSession()` líneas 354–445 se crea `readAccesses`, se otorga un grant Workspace (`access.grantAfterVerifiedOpen()` líneas 384–392) y **tres grants Reality adicionales** `financeGrant`, `objectiveGrant`, `matterGrant` mediante `grantRealityRead()` (líneas 403–412). Se construye `FaroV5FederatedSearchSurfaceAdapter` con fuentes Finance, Objectives, Matters (líneas 413–440) y se entrega `Session.searchReadPort` no-nulo.
- Los grants nacen durante la apertura de `FaroV5V2CoreDevAuthority.open()` incluso si `FaroV5SurfaceHost.install` **no** recibe `searchReadPort`. No se ha probado filtración; el UI no vería los hits si no monta el port. Pero el diseño G0 original exige que un Chat local no conceda por defecto acceso de búsqueda a otros owners: ese requisito NO queda demostrado por ocultar el port.
- `Session.revokeSearchReadingOnPause()` líneas 1054–1061 cierra **los cuatro** grants sin posibilidad de revivirlos por el mismo Session; documenta explícitamente que el reingreso exige nueva apertura explícita. Por eso mostrar Buscar útil tras suspender/reanudar no puede basarse en un regrant silencioso.
- `v5/app/src/main/kotlin/ar/com/faro/v5/app/FaroV5WorkspaceSearchSurfaceAdapter.kt` blob `99fe7a31b5ed62344101ea6d59c558d2410d3623` implementa `FaroV5SearchReadPort` para sólo Workspace canónico (fuente `FaroV5WorkspaceSearchReadSource.kt` blob `dca8414aa0ddddf39c839befd281367390a148bf`). Por lo tanto existe un adaptador certificado reutilizable para separar la rama Workspace sin crear otra base.
- La federación actual `FaroV5FederatedSearchSurfaceAdapter.kt` blob `538f219d858bf2e6f4616512638731fac901467e` declara explícitamente FOUR owners. Reemplazar el objeto por `workspaceSearch` con selección explícita de modo **antes** de crear grants Reality es técnicamente factible en el grafo actual, pero no está implementado ni certificado en G0.
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevActivity.kt` @ `50fb76df7e3b9ae26adbfaf82e580065b7a66c25` tiene allowlist literal y launcher técnico. No ampliar `acceptsSyntheticEnrollment`; no subclasificar Activity; el nuevo paquete debe usar una Session en modo Workspace con identidad/raíz propias.

## B2 — Evidencia anterior que se conserva intacta
- W10A `47525430976` y W10B `47529976037` prueban Search/drawer y selección existentes para sus variantes, no una nueva Session sin grants Reality.
- W09 `47524285698` prueba Radar contextual con owners autorizados; no debe reaplicarse como permiso inicial G0.
- W11-A `47606666930` prueba lifecycle y distribución DEV; el nuevo modo no puede alterar su ruta por defecto. No volver a correr suites B7 intactas por inercia; una futura alteración del código común requiere una **prueba diferencial de compatibilidad** dirigida al nuevo branch de construcción.

## B3 — Alternativas y decisión
| Opción | Evaluación |
|---|---|
| A. No pasar `searchReadPort` al shell | RECHAZADA como política de grants: siguen creados en `openSession` |
| B. Nueva autoridad Workspace reimplementando bootstrap/recovery | RECHAZADA: duplicaría WAL/lease/puntero/SQLite y arriesgaría carrera |
| C. Modo cerrado y tipado `WORKSPACE_ONLY` en `FaroV5V2CoreDevAuthority`, que **evita construir los tres grants Reality** | PREFERIDA CONDICIONAL: mínima corrección explícita y semántica fail-closed |
| D. Deshabilitar búsqueda federada globalmente | RECHAZADA: rompe W10/W11 y los owners certificados |
| E. Borrar grants inmediatamente después de otorgarlos | RECHAZADA: emite autoridad temporal innecesaria, hay carrera y revocación posterior |

## B4 — Solución y actualización de rutas exactas (NO READY)
- Contrato: `Session` debe tener modo **WORKSPACE_ONLY** para el host G0, y mantener **LEGACY_FEDERATED** exclusivamente para lanzadores DEV existentes. La selección debe ocurrir antes de crear `financeGrant`, `objectiveGrant`, `matterGrant` y de construir el federador. `WorkspaceSearchSurfaceAdapter` puede satisfacer `FaroV5SearchReadPort` como salida; para LEGACY_FEDERATED se conservan todos los tests históricos y el mismo comportamiento.
- Preferir argumento de constructor/enum interno **cerrado** y requerido explícitamente por el launcher G0. Garantizar que el modo nuevo no habilita elevación de UID/owner, no llama `openAssistantPorts`, no altera los métodos de apertura de Finance9 ni los owners existentes. La elección de default deberá respaldarse con una prueba de regresión focalizada (no cambiar default silenciosamente).
- En G0 inicial: se admite mostrar Buscar **no disponible** hasta que exista gesto de apertura y propietario de grant Workspace coherente con `onPause`; nunca devolver resultados antiguos tras pérdida de foco.
- El anterior contrato de cinco rutas queda **SUPERADO**. Las siguientes seis son CANDIDATAS, no permiso READY: 
  1. `v5/app/build.gradle.kts` (variante/test exclusivo).
  2. `v5/app/src/productFirstDev/AndroidManifest.xml` (offline/un launcher).
  3. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFirstDevActivity.kt` (host directo a Chat).
  4. `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevAuthority.kt` (modo Workspace-only SIN grants Reality, legado compatible).
  5. `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4G0ProductFirstHostAndroidTest.kt` (deltas + compatibilidad).
  6. `.github/workflows/faro-v5-product-first-g0-android.yml` (CI API35 sólo deltas+manifest).
- No borrar fuentes ni heredar manifest de W11; revisar los 6 paths exactos con B5, permisos READY, preflight por ruta y CAS antes de B6. Cualquier séptima ruta requiere un nuevo delta documentado.

## B5 — Riesgos y pruebas nuevas propuestas (NO RUN)
| Caso | Ataque / escenario | Condición de aceptación |
|---|---|---|
| G0-S01 | Crear Session G0, Reality contiene Finance/Objetivos/Asuntos sintéticos | **NO** se crean grants de esos owners; no hay hits de esos dominios ni port asociado |
| G0-S02 | Abrir launcher W11/V2 heredado con mismo código común tras la nueva rama | Comportamiento federado histórico se conserva bajo modo legado; test de compatibilidad focalizado, no repetir W10/W11 B7 completo |
| G0-S03 | Doble giro de foco/rotación con Search Workspace activo | Epoch revocado nunca se reactiva solo; contenido anterior desaparece, nueva lectura requiere grant autorizado |
| G0-S04 | Intent manipulado para elegir modo / reabrir desde otra app | Modo no es elegible por Intent; host verifica package ID exacto, sandbox, debuggable y origen local |
| G0-S05 | Inyectar Search Federated/Finance al SurfaceHost nuevo | Composición/contrato impiden montar owner no admitido; sin retorno de datos ni mutación |
- Añadir 5 pruebas a las 9 G0-T01..09 del contrato anterior: **14 casos diferenciales propuestos, 0 ejecutados**. Son criterios nuevos por rama de código; no certificaciones Android.

## Puerta y cierre
- Permiso `FARO_PROTOCOL_WORK_PERMIT.json`: BLOCKED con cero rutas. Writer de implementación NO autorizado. W11-B NO_READY_B6 y G15 Finance Apply/receipt previo INCONCLUSO; NO reintentar.
- La recomendación es **resolver los grants con código diferencial tras autorización explícita**. Hasta entonces, fase G0 sigue de diseño: sin APK, sin CI funcional, sin app lista. Guard de este commit documental debe resultar SUCCESS y writer quedar RELEASED para cerrar esta unidad.
- NO activar V2 productiva/Auto/Noche, APIs pagas, dispositivos, datos reales, importación de W11 ni cambios fuera de rama.
