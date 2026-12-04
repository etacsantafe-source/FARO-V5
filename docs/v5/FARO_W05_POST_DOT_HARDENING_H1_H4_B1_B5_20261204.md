# FARO V5 — W05 post-Dot · auditoría de endurecimiento diferencial H1–H4 (B1–B5)
Fecha: 2026-12-04 (Argentina). Unidad `S4_W05_POST_DOT_HARDENING_H1_H4_TEST_ONLY`. Base verificada `a18fb9729bcf1e5236083894a7584aeb28ffdb5f`. Rama `work/s3-night-20261102`. Esta preauditoría NO concede READY ni declara ejecución.

## B1 — Evidencia técnica verificada
El cierre W05 A3D está en `docs/v5/FARO_S4_W05_A3D_GLOBAL_AND_W05_CLOSED_DEV_B7_20261204.md`: código `07f274ceffee26f04c4cd76b4f1b2dbb34eb2de7`, CI `47261633155` SUCCESS, 24/24 XML originales (JVM integral 1, mantenimiento 17, Android API35 6), APK DEV aislada, guard final checkpoint `47263721377` SUCCESS. Writer remoto RELEASED epoch 2998, permiso BLOCKED. B7 previos A3A2/A3B0/A3B1/A3C0 y P1/P2 reutilizados, NO repetir. A3D prueba cadena auténtica, WAL, receipts, dos lotes, crash, Undo, ticket SQL14 y denegación de puntero viejo en lectura. En `Sql16DevRecipeSaveHost.kt` existe comprobación de identidad principal, epoch, foreground y revalidación en preflight/COMMIT. Sin embargo la aceptación A3D no aísla los cuatro casos adversariales de operador de **escritura** siguientes.

## B2 — Comparación y reutilización
V4.4 aporta las invariantes históricas AtomicApply/Undo/idempotencia pero no autorización para mutar datos en V5 ni prueba SQL16. Reusar `S4W05KitchenGlobalDevAcceptanceTest.kt`, el fixture `mount()` de los cinco almacenes reales, `Sql16DevRecipeActor`/host DEV y los puertos de generación ya certificados. Comparar `snapshot(m)` de Kitchen/stock antes y después de cada rechazo; la preparación/review pendiente puede crear filas Workspace, nunca recibo ni efecto Reality. No alterar código productivo, kernel, UI, DB o los 24 B7 certificados.

## B3 — Alternativas
Elegir JUnit dirigido JVM de casos negativos con identidad de generación, revocación entre APPROVED→COMMIT, epoch nuevo e identidad de principal ajeno. Usar únicamente el fixture auténtico integrado existente, NO simular éxito mediante mocks y NO repetir la aceptación global ni Android ya aprobados. Descartar nuevas migraciones, transacción comercial-financiera (corresponde a W06), cambio de protocolo, permisos globales, limpieza de evidencia ajena y servicios de pago.

## B4 — Contrato, matriz y rutas exactas
Un solo paquete TEST_ONLY B6 de DOS rutas:
1. `v5/app/src/test/kotlin/ar/com/faro/v5/app/S4W05KitchenGlobalDevAcceptanceTest.kt`
2. `.github/workflows/faro-v5-w05-post-dot-hardening-h1-h4.yml`

H1: el puntero de generación predecessor válido como archivo pero no seleccionado NO abre un escritor SQL16 (nunca entra al callback), sin cambiar Reality/stock.
H2: revocación foreground **después de aprobar** receta, antes de Apply: no COMMITTED, no receta ni receipt, a pesar de review Workspace.
H3: review APPROVED en epoch 11, intento en epoch 12 con mismo principal no puede materializarse; ningún efecto Reality.
H4: review APPROVED por principal A, intento con principal B sobre misma conversación y misma generación no puede producir receipt; isolation principal.
Mantener la comparación de snapshots y rechazo explícito por caso. Workflow: parent READY exact2, preflight, Gradle dirigido solo `hardenW05*`, verificación de cuatro XML JUnit originales, subido de artefacto por SHA y digest verificable. Si JVM exige dependencias/caché, reintentar de manera controlada. El cierre H5 exige guardia, CI, XML original, SHA, permiso BLOCKED y CAS RELEASED.

## B5 — Auditoría adversarial y GO condicionado
GO únicamente TEST_ONLY tras guardia documental SUCCESS, READY exact2 **separado**, writer CAS y preflight. STOP si algún contexto APPROVED se confirma tras revocación, si principal/epoch ajeno obtiene receipt, si la generación predecessor abre escritura, si Reality/stock cambia, si hay skips o si no se consigue evidencia XML original. Una detección de vulnerabilidad exige nueva auditoría y permiso concreto para parche productivo, jamás corregir sin READY de rutas nuevas. Mantener SQL16/V2 productivos, pagos, stock de usuario, Apply ampliado, Auto/Noche, G15 físico y APIs pagas OFF. `main`/V4.4 intactos. El riesgo de atomicidad entre Household+Finance y W07 se dirige exclusivamente a W06 y requiere evidencia propia.

## B6 y B7
**NOT_RUN** al publicar este documento; no declarar hardening cerrado por una auditoría documental.