# FARO V5 — Fase 2 G0 · Host aislado Chat-first · B1–B5

Fecha 2026-12-08 (Argentina). Unidad documental: S4_PRODUCT_FIRST_F2_G0_ISOLATED_HOST_DESIGN_20261208.
Baseline: 600d26d12ccf7cebee8b505e7688d34e09346936, rama work/s3-night-20261102.
**Estado: PREAUDIT_B1_B5_DOCUMENTED · B6_NOT_RUN · PERMISSION_BLOCKED · NO_READY.**
La elección propuesta NO es todavía permiso de programación, APK ni aceptación G15.

## Decisión técnica condicional

Elegir como candidata una variante de desarrollo **productFirstDev**, application ID propuesto **ar.com.faro.alpha.productfirstdev**, con Activity independiente **FaroV5ProductFirstDevActivity** que presenta directamente el shell Compose en Chat, sin la pantalla técnica W11 ni permisos de owner por defecto. Reutilizar los puertos canónicos existentes de Workspace y el shell; no clonar el runtime, no habilitar producción ni heredar acceso financiero. El ID está reservado como propuesta: colisiones y resultado de compilación requieren prueba futura.

## B1 — Fuentes, implementaciones y límites comprobados

- Fase 1: FARO_PRODUCT_PHASE1_22_FLOWS_MATRIX_20261208.md y FARO_PRODUCT_PHASE1_UX30_MATRIX_20261208.md; ninguno LISTO_REAL. P00 D02–D11/P06 U01–U07 Chat-first/drawer/confirmación aprobados. Fase2 G0 depende de FARO_PRODUCT_PHASE2_P0_EXECUTION_MAP_NO_READY_20261208.md. No modificar decisiones ya aprobadas.
- v5/app/build.gradle.kts (blob 19ef50184fddc2e0743f7adafd4ba5588d799e99): default applicationId ar.com.faro.alpha, versionCode 66, minSdk 29, targetSdk 36, build types v2CoreDev/w01FinanceDev/s3IntegratedDev distintos y flag especial W11. La nueva variante debe ser mutuamente exclusiva de las opciones de instrumentación legacy.
- v5/app/src/main/AndroidManifest.xml (8596555bd6e11804af69da3d3cd1e3aa7454ef2c) incorpora INTERNET, base allowBackup=false. v5/app/src/v2CoreDev/AndroidManifest.xml (d1e8b2ccced0425d15e46bd06f5612bda55dc8dc) elimina red, servicios/providers/receivers y declara exactamente un launcher V2. El manifiesto final de G0 tiene que verificarse después del merge: initWith de Gradle NO implica reutilización automática del manifest de otra variante.
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevActivity.kt (50fb76df7e3b9ae26adbfaf82e580065b7a66c25): onCreate construye ScrollView/LinearLayout con botones DEV. La entrada Compose requiere openLocalChat; la condición s4NavigationMode compara clase EXACTA y setup sintético. Heredar esta Activity NO produce producto Chat-first y podría omitir Herramientas; el launcher instalado W11 NO se edita.
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5SurfaceHost.kt (b0e2a4ae88c7358d3c8a6b84ee2c9d3cd948b5e2): install acepta ComponentActivity y Workspace/Timeline/Composer/Selection/Home/Review/Apply/Assistant opcionales. Si no hay stock, su backstack empieza Chat; s4NavigationMode=true habilita navegación de producto. No requiere un segundo shell.
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevAuthority.kt (d04979dbfa1b306d6cb738cfeb2796ae35186ff9): open() crea stores en raíz privada con lease, y Session entrega workspaceReadPort, timelineReadPort, selectionPort, composerPort, searchReadPort. assistantPorts sólo se abre con admission válida; **NO invocarlo en G0**. La política de packageName y grants por owner se debe inspeccionar antes de cualquier binding extra.
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ShellNavigation.kt (4e22f166e308d1d21c55dfedd1c6547862e92183) ya incluye drawer, Herramientas, Buscar, fijados y recientes; código de Chat en FaroV5ActiveChatScreen.kt (fe4c6f7ece0ff92593a233f2a290b60e19597d9e) preserva separación de Review y recuperación incierta. No duplicar su lógica.
- Certificaciones REUTILIZADAS sin ejecutar: W10A CI47525430976 Buscar/Herramientas 1/1; W10B CI47529976037 Chat restaurado 1/1; W09 CI47524285698 Radar 1/1; W10Q CI47574579443 recibos sintéticos; W11-A CI47606666930 4/4. Última guardia documental 48106563830 SUCCESS. W11-B NO_READY_B6, Finance Apply/receipt G15 INCONCLUSO. Writer inicial RELEASED epoch 3627 y permiso funcional BLOCKED, rutas vacías.

## B2 — Comparación y reaprovechamiento sin repetición

| Necesidad | Reutilizar | Rechazar |
| --- | --- | --- |
| Chat/drawer | SurfaceHost + Workspace canónico y evidencia W10A/B | Activity W11 con botones ocultos, segundo grafo o chat falso |
| Datos | Un root PRIVADO por UID con SQLite/lease V5 | Importar/copiar W11, W01, V4.4 o datos del usuario |
| Permisos | Grants por owner/epoch/foreground, Review explícita | Acceso Finance/Radar/Apply sólo por entrar al shell |
| UX | Un buscador, drawer, mensajes locales y estados honestos | UI que simula saldo 0, radar verde o IA remota |
| Código de V4.4 | Referencias P02/P03 de experiencia histórica | Clonar runtime o recuperar bloqueo global de navegación |

## B3 — Fuentes oficiales actuales y opciones

1. https://developer.android.com/build/build-variants y https://developer.android.com/build/manage-manifests — ADAPTAR buildType/sourceSet y confirmar merged manifest real, no inferirlo por Kotlin.
2. https://developer.android.com/develop/ui/compose/state-saving — ADAPTAR persistencia visual mínima; el estado durable vuelve del Workspace; tokens/grants/fingerprint no reviven desde Bundle.
3. https://developer.android.com/guide/components/activities/activity-lifecycle — ADAPTAR controles foreground/top-focus, cierre de recursos e invalidación de consultas al cambiar foco/rotar.
4. https://developer.android.com/identity/data/autobackup — VERIFICAR allowBackup y política de device transfer/extraction por SDK; no declarar backup imposible sólo por un atributo.
5. Opción A modificar título/botones V2 y ejecutar openLocalChat en onCreate: RECHAZADA, apertura prematura y autoridad de pruebas mezclada.
6. Opción B Activity DEV independiente con SurfaceHost y Session SOLO Workspace: **PREFERIDA CONDICIONAL**; requiere tests exactos antes de READY.
7. Opción C usar W01 nativa como landing, clonar owners/SQLite o habilitar todos los grants para simplificar: RECHAZADA por UX/seguridad.

## B4 — Contrato arquitectónico G0 y B6 candidato, TODAVÍA sin permiso

**Identidad**: buildType productFirstDev, applicationId ar.com.faro.alpha.productfirstdev, label FARO Producto DEV, versionNameSuffix -productfirstdev, manifest exclusivo, exactamente UN MAIN/LAUNCHER exportado y componentes restantes no exportados o ausentes; no INTERNET/ACCESS_NETWORK_STATE/POST_NOTIFICATIONS/WAKE_LOCK/boot/alarm/biometría/foreground service/OS delivery, sin pagos, sin Auto/Noche. Verificar Android manifest final y data extraction.

**Compilación**: sourceSet propio productFirstDev; evaluar inclusión de src/v2CoreDev/kotlin para reutilizar Authority de forma explícita y acotada (W01 ya lo usa). Compilar símbolos DEV adicionales NO permite publicar sus Activities ni montar helpers de test. Prohibido introducir código de G0 en build shipping/debug u otras variantes. Mantener FaroV5HostCertification.V2_ACTIVE_ENABLED=false.

**Root**: privado noBackupFilesDir/faro-product-first-dev-root dentro del nuevo UID; cero path absoluto, copia SQL16/W11, symlink, root externo, secrets o importación real. Inicio asincrónico idempotente sólo en lifecycle apto. Bootstrap local de Workspace vacío es aceptable; data REAL de otros UID no. Lease perdido, journal dudoso o puntero inconsistente = FAIL CLOSED sin borrar nada. Session única, cierre verificado/recovery V5.

**Activity**: clase nueva ComponentActivity, no subclase FaroV5V2CoreDevActivity. Directo a shell Chat con indicador de carga/denegación humana, nunca botón técnico. Una vez abierta sesión, SurfaceHost.install(activity, workspaceReadPort, timelineReadPort, selectionPort, composerPort, s4NavigationMode=true, assistantRequestMode=EXPLICIT_CONSULT, reviewDisclosureMode=EXPLICIT_OPEN). En G0 dejar nulos reviewPort, applyRequestPort, assistantTurnPort, homeReadPort, radarPortFactory, finance/stock/other owner factories y grants. searchReadPort sólo si su policy Workspace-only está auditada. Mensaje humano visible para IA no configurada; NO generar respuesta falsa ni Apply automático.

**Semántica**: Chat real local permite escribir, seleccionar y abrir conversaciones. Inicio/Finanzas/otros módulos explican no disponibilidad hasta su unidad, no permiten acciones sin owner ni muestran cero falso. Nuevo chat y selección siempre confirmados por Workspace; no cache inventado. En onPause/top-focus se invalida toda lectura efímera; al volver no se revive permiso. Sólo la fuente canónica de Workspace restaura drafts/selección, nunca un token guardado con rememberSaveable. Al destruir cerrar Session/lease/stores una vez; NO auto-replay de Apply.

**Cinco rutas literales propuestas para futura unidad G0-B6** (sujetas a B1–B5 revisados, guard y READY independiente):
1. v5/app/build.gradle.kts — build type, flag test exclusivo y sourceSet.
2. v5/app/src/productFirstDev/AndroidManifest.xml — manifest offline aislado.
3. v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFirstDevActivity.kt — Activity nueva/Session/shell.
4. v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4G0ProductFirstHostAndroidTest.kt — pruebas dirigidas.
5. .github/workflows/faro-v5-product-first-g0-android.yml — Android API35, XML originales, app+runner hash/firma/merged manifest.

No hay permiso para modificar esas rutas hoy. Si surge una sexta (recursos de backup, adapter común o policy) requiere auditoría B1–B5 diferencial, permiso exacto aparte. **No ampliar FaroV5V2CoreDevPackagePolicy.acceptsSyntheticEnrollment** por sufijo ni habilitar UID en código certificado sin cobertura.

## B5 — Pruebas futuras mínimas G0, NO RUN

| ID | Delta nuevo propuesto | PASS exigido |
| --- | --- | --- |
| G0-T01 | Build y merged manifest exactos | ar.com.faro.alpha.productfirstdev, único launcher, sin red ni receiver/provider/service, firma/UID nuevos, backup auditado |
| G0-T02 | Primera apertura nueva raíz vacía | Chat Compose inmediato tras apertura segura, sin pantalla DEV; sin dinero, IA o recibo ficticio |
| G0-T03 | Inicio/Finanzas sin owners | No $0 ni “todo tranquilo”; acciones no disponibles, ningún Apply |
| G0-T04 | Dos chats, draft, rotación y reentrada | Workspace real conserva selección/draft; grants no reviven por saved state |
| G0-T05 | Split/top-focus y retorno | Consulta protegida redactada; nueva lectura sólo con gesto autorizado |
| G0-T06 | Root symlink, lease perdido o pointer inválido | Fail closed sin overwrite, bootstrap duplicado o adoptar otros UID |
| G0-T07 | Doble launcher / proceso cerrado | Un Session/lease, sin crash ni doble inicialización |
| G0-T08 | Aislamiento frente a otros paquetes | W11/W01/S3 y main intactos, no datos cruzados ni secretos |
| G0-T09 | Scope de build y CI | Cambia sólo G0, XML originales del nuevo SHA; ningún test histórico recontado |

## Condiciones de salida

- B1–B5 documental: se eligió diseño condicional y se identificaron rutas y riesgos. **No confundir diseño con código ejecutado**.
- B6 FUNCIONAL: NOT_RUN; B7 FUNCIONAL: NOT_RUN; TESTS: 0/9 ejecutados; G15: NO_TOUCH.
- STOP si hay conflicto de packages, firma, root o permisos, o hace falta tocar un owner/kernel no previsto.
- Para implementar en siguiente turno: confirmar diseño/herramientas y código, guard documental del SHA, nueva aprobación humana de alcance G0, permiso READY con rutas literales y preflight, CAS writer, CI Android, B7. “Continuamos” no equivale a una autorización de Activate/Apply o G15.
- W11-B y cualquier prueba física siguen BLOCKED. Permiso funcional permanece BLOCKED y rutas vacías. No automatizaciones, pagos, APIs pagas ni datos productivos.

Cierre documental pendiente hasta verificar guardia por SHA y writer RELEASED.
