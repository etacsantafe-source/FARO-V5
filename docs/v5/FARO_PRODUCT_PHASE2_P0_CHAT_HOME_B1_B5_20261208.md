# FARO V5 · PRODUCT FIRST F2 · P0-01 Chat / P0-02 Inicio-Radar · B1–B5 diferencial
Fecha 2026-12-08 (Argentina). Unidad documental `S4_PRODUCT_FIRST_F2_P0_CHAT_HOME_PREAUDIT_20261208`.
**Estado: PREAUDIT_DOCUMENTED_NO_READY.** Se prohíben B6/código, CI de funcionalidad, G15, instalaciones y nuevos grants. Este documento no otorga permiso. Baseline remoto `14d0631c675c0fccf54e2bdb6787d80c102fbd47`.

## B1 — Evidencia / autoridad y decisiones ya aprobadas
- Fuente canónica: `FARO_PRODUCT_PHASE1_22_FLOWS_MATRIX_20261208.md`, `FARO_PRODUCT_PHASE1_UX30_MATRIX_20261208.md`, handoff, P00 D02–D11, P05 F01/R01/R02/C01/C02, P06 U01/U02/U05/U07 y UX01–UX12/22/23/27/28. No reabrir decisiones ni inferir aprobado U08–U11.
- W10A `7717b533bb2f9da22660274333440fd2a3496711` CI `47525430976` API35 1/1: un Buscar en cabecera y Herramientas contraído/expandido con semántica. W10B `88b3c94f63e6a7169db775b20341efe999d6764c` CI `47529976037` 1/1: Chat nuevo versus existente tras recreación. W10C guardado explícito de draft permanece certificado en su alcance; no repetir por inercia.
- W09 `7f2c5026a2288cf0c7376debfcc5829a76eed31c` CI `47524285698` 1/1: señales contextuales, límite 4, grants parciales y Matter exacto sin mutación. W11-A `b94a8cf942f3d7a2f5108c122d82c7f65e841340` CI `47606666930` 4/4: recuperación de PID/IME/foco/split sobre sandbox; no equivale a Chat landing G15. W10Q CI `47574579443` integra 4 receipts distintos sintéticos.
- Código del HEAD: `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ShellNavigation.kt` @blob `4e22f166e308d1d21c55dfedd1c6547862e92183`: `FaroV5ShellScaffold` tiene `destinationContent` que por defecto muestra no disponible; recibe Workspace/Timeline/Composer/Review/Apply/Assistant/Home ports como opcionales y `s4NavigationMode=false` por defecto. Drawer S4 ya implementa Herramientas, fijados y recientes, pero falta aceptación cotidiana del host.
- Código del HEAD: `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ActiveChatScreen.kt` @blob `fe4c6f7ece0ff92593a233f2a290b60e19597d9e`: Review separado de enviar y estado RecoveryRequired. `FaroV5HomeReadCoordinator.kt` @blob `fbca98510e8dd16f2dd7dd30f83ec384575f66ca` y `FaroV5HomeIndicators.kt` @blob `ea98810c4a59056af8633bb81008f3fed090cdd1`: fuente faltante = UNKNOWN, no cero.
- El launcher `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevActivity.kt` @blob `50fb76df7e3b9ae26adbfaf82e580065b7a66c25` crea `LinearLayout/ScrollView` con botones DEV y sólo después `openLocalChat()`. Además habilita configuración S4 cuando `javaClass == FaroV5V2CoreDevActivity::class.java`; copiar/subclasificar la Activity sin revisar ese chequeo puede dejar la nueva UI sin Herramientas. Es brecha de host candidato, NO bug confirmado de W11 instrumental.
- `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5RadarPanels.kt` @blob `39bb754d3b83068f56feb1449f1f6c8844879c77` muestra Radar en Inicio/Chat/Matter vía consultas efímeras. Jamás convierte un hallazgo en Reality. La suite G15 previa fue parcial y no certifica esta UX final.

## B2 — Comparación y no duplicación
- V4.4 se conserva sólo como referencia read-only desde P02/P03: entrada Chat, cold start de chat vacío válido, jerarquía de módulos e Inicio contextual. NO copiar su bloqueo global, datos, runtime ni pantallas Radar como raíz.
- V5 S3/W09/W10 tiene Workspace canónico, drawer, header, Radar y grants. El delta es una **entrada de usuario única** con esos puertos realmente montados en una variante aislada, no volver a implementar Buscar/Herramientas/Chat ni repetir XML históricos.
- P0-01 y P0-02 deben compartir shell y navegación, pero no heredar grants: abrir Inicio, Chat o Asuntos no concede automáticamente lectura Finance/Household/Matters.

## B3 — Investigación externa y alternativas (referencias, no paquetes adoptados)
- [Android state saving](https://developer.android.com/develop/ui/compose/state-saving): `rememberSaveable`/SavedStateHandle conservan UI transitoria; datos durables y permisos deben reconstruirse desde fuentes canónicas. **ADAPTAR** separación de estado visual versus Workspace; nunca serializar token/lease/receipt incierto en Bundle para restaurar autoridad.
- [Android Activity lifecycle](https://developer.android.com/guide/components/activities/activity-lifecycle): multi-window puede dejar una Activity visible sin foco; `onPause` no debe hacer escrituras de base ni red. **ADAPTAR** invalidez inmediata de consulta efímera y redacción por pérdida de foco, con owner que controla COMMITTED.
- [Compose testing semantics](https://developer.android.com/develop/ui/compose/testing/semantics): los selectores de UI prueban semánticas y accesibilidad, no equivalen a TalkBack hablado. **USAR como referencia** de nuevas pruebas mínimas; lectura real TalkBack queda en gate posterior.
- Alternativa A reutilizar launcher W11 DEV con botones y disfraz visual: **DESCARTAR** (no es Chat landing ni separación de producto). Alternativa B nuevo host DEV aislado que compone el shell y puertos existentes bajo política explícita: **PREFERIDA CONDICIONAL**, requiere diseño exacto de package, firma y root. Alternativa C clonar owners/SQLite o montar todo con permisos globales para simplificar: **RECHAZAR** (duplica autoridad, riesgo de filtración). Ninguna alternativa está autorizada para B6.

## B4 — Solución unificada provisional por recorrido, sin código
### P0-01 Chat
1. Al iniciar un futuro paquete candidato **distinto de W11 actual**, presentar Chat directamente. Un chip/indicador de capacidad local puede explicar `SIN_CONEXION/IA_NO_CONFIGURADA` sin bloquear escritura ni mostrar panel de pruebas. Sin login ni servidor obligatorio.
2. Fuente de conversación activa, mensajes, pin, recientes, draft, candidato y recibos = Workspace canónico; no inventar IDs ni recuperar chat viejo vacío archivado. Selección de root y conversación confirmada por owner, no por cache de UI.
3. Conservar drawer Chat-first y única búsqueda de W10A. `s4NavigationMode` debe habilitarse por admisión explícita y segura de variante, **no** alterando `javaClass==` global ni permitiendo que cualquier paquete obtenga grants.
4. Review/APPLY: mostrar campos humanos; estados `INPUT`, `CANDIDATE`, `REVIEW`, `UNKNOWN`, `COMMITTED`, `RECEIPT` diferenciados. Sin modelo, usar operaciones manuales; UNKNOWN sólo consultar receipt original. No expedir apply desde una pantalla de consulta.
### P0-02 Inicio y Radar
1. Inicio lee indicadores locales y Radar C sólo tras grants por owner, con máximo cuatro señales materiales no duplicadas. Falta de fuente = PARCIAL/SIN_DATOS/NO_AUTORIZADO, nunca `todo tranquilo` ni `0` ficticio.
2. Contexto Chat permite explicar un hallazgo con fuente/asOf/cobertura; Asuntos requiere selección de Matter exacto propia. Pérdida de foco/revocación cancela lectura y oculta resultado sin preservar snippets protegidos.
3. El feedback del hallazgo sería observacional/Auxiliary, sin acción sobre Matter/Finance. Si el historial/feedback completo no está montado, decir `NO DISPONIBLE`, no simular estado concluido.
### Rutas existentes candidatas a tocar SOLO después de otra autorización
- `v5/app/build.gradle.kts` para variante aislada **si** el contrato de build demuestra necesidad; proponer nueva source set y Activity en `v5/app/src/<NEW_PRODUCT_DEV>/...` (ruta aún no fijada ni aprobada).
- `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ShellNavigation.kt` y `FaroV5ActiveChatScreen.kt` únicamente para deltas reproducidos de presentación; priorizar adapter/host nuevo y reutilizar el shell sin tocarlo.
- `FaroV5HomeIndicators.kt`, `FaroV5RadarPanels.kt` sólo si la unión del host demuestra defecto o necesidad real; no tocar owners ni catálogo sin evidencia.

## B5 — Auditoría adversarial previa y pruebas diferenciales MÍNIMAS propuestas (NO EJECUTADAS)
| ID | Caso NUEVO (no volver a correr W10A/W10B/W09 por inercia) | PASS exigible / STOP |
|---|---|---|
| P0C-T01 | Lanzamiento normal con un chat reciente elegible vacío y otro archivado vacío | Abrir Chat directamente; reutilizar sólo el elegible, conservar draft; sin chat inventado ni botones de test |
| P0C-T02 | 8 conversaciones no fijadas y 2 fijadas | 7 recientes visibles, fijados fuera del cupo; Ver todos sin duplicar ni perder selección |
| P0C-T03 | Draft no enviado, cambiar Inicio→Finanzas→Chat, rotar y matar proceso del nuevo sandbox | Restaurar el draft desde Workspace cuando corresponda; no guardar token/grant/Apply como estado recuperable implícito |
| P0C-T04 | Conversación/Workspace ausente o restaurado con epoch distinto durante búsqueda | Mostrar indisponibilidad; nunca seleccionar chat cacheado ni snippet revocado |
| P0C-T05 | Sin IA ni Internet enviar una intención básica ambigua | Texto y borrador local operativos, pedir nombre/moneda humana; cero respuesta ficticia de IA y cero Apply automático |
| P0H-T01 | 1 de 6 fuentes Radar con permisos y otras denegadas | Cobertura PARCIAL, score desconocido, nunca `todo tranquilo`/cero |
| P0H-T02 | 5+ señales válidas, duplicados y una caducada | Máximo 4 distintas, orden material, fecha/fuente visible y caducada no promocionada |
| P0H-T03 | Perder foco en split tras consulta de Objetivos o Matter | Redactar y revocar sin restore automático al recuperar foco; repetir sólo lectura con gesto nuevo |
| P0H-T04 | Abandonar Inicio, buscar Matter relacionado y volver a Chat | Hallazgo sólo del Matter autorizado; feedback no muta Reality, receipt y historial separados |
**STOP B6:** no están cerrados ni autorizados: identidad/UID nuevo, dueño de apertura, política de read grants, asignación real de rutas, pruebas Android de los deltas y decisión de implementación formal. No ejecutar pruebas hasta que exista permiso exacto B1–B5 y guardia.

## B6/B7 de esta fase
**B6 FUNCIONAL: NOT_RUN. B7 funcional: NOT_RUN.** Sólo se propone publicación documental de preauditoría y puntero. Mantener W11-B NO_READY_B6, V2 productiva/Auto/Noche OFF, sin G15 y sin reabrir XML PASS.
