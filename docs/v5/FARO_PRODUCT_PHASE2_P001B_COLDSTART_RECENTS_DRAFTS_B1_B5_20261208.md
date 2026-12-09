# FARO V5 · PRODUCT FIRST F2 · P0-01B (D08, recientes, fijados, borradores) · B1–B5 diferencial
Fecha local de preparación: 2026-12-08 (Argentina). Unidad DOC_ONLY: S4_PRODUCT_FIRST_F2_P001B_COLDSTART_D08_RECENTS_DRAFTS_PREAUDIT.
**Estado: B1–B5 DOCUMENTADOS, PREAUDIT_NO_READY, B6/B7 NO EJECUTADOS.** Este documento NO autoriza código ni un nuevo grant.
Baseline remoto: a391219e4cc6a2690476e33d51fed3dee682d038. Guardia B7 previa 48207458085 SUCCESS y writer previo RELEASED 3657. P0-01A B7 6/6 está congelada. Permiso actual BLOCKED, paths [].

## B1 — Evidencia y requisitos aprobados (no confundir con funciones certificadas)
- P00-D02 Chat como landing; P00-D05 siete recientes NO fijados, fijados fuera del cupo, Ver todos/Ocultar anteriores, archivados recuperables; P00-D08: en cold start reutilizar únicamente la conversación no archivada MÁS RECIENTE si está realmente vacía; si no, crear nueva; jamás rescatar vacíos antiguos. Fuente docs/v5/FARO_S4_P00_DECISION_AUTHORITY_MATRIX_20261112.md @blob 09d47f8a5c2ed5f02a97a4b1c68aec50ffd5ea41.
- P06 U07 y UX01/UX06/UX07/UX08/UX22/UX23 priorizan accesibilidad, selección canónica y borradores persistidos sin autorizar copiar V4.4. Fuente docs/v5/FARO_S4_P06_FINAL_UX_SPEC_20261113.md @blob c347360157a14bea7e6a3c5571ef1903be3ecb3c.
- G0 14/14 API35 en 48117897806; P0-01A 6/6 API35 originales en 48206196989, guardia final 48207458085, código final a59f665f94454c9a9c65ca075922d6084be570ef, checkpoint a391219e4cc6a2690476e33d51fed3dee682d038. No repetir suites anteriores ni confundir DEV con G15/producto.
- ConversationWorkspaceStore.kt @blob cf2be380d780c8dd0b64b80a9a60139cc2203c41, líneas 1467-1538: createAndSelect reutiliza SOLAMENTE activeConversationId si no archivado, sin pending review, draft.text vacío y timeline.messages vacío. No compara con el más reciente no archivado. Tiene transacciones SQLite BEGIN IMMEDIATE, CAS de revisión, receipts e idempotencia. ConversationSelectionT2Test.kt @blob 5bd4a4e8bdccba7cd27f5c930352b590de2aa337 prueba activo vacío y draft no vacío, pero NO el caso más reciente frente a activo antiguo.
- ConversationWorkspace.kt @blob bd3834a2a5dab94b9240a3d556934c3d46c2b1ff: ConversationWorkspaceProjector RECENT_LIMIT=7, pinned aparte, older/archived recuperables. El shell FaroV5ShellNavigation.kt @blob d5790925cee5a4ba2e607b4eac3a185df06d23b4 expone Ver todos y no habilita filas archivadas; no asumir que el orden es fiel al último mensaje.
- HALLAZGO P001B-B1-R02: en WorkspaceStore revisado, activity_ms se escribe al crear y al persistir cambios de metadatos, y se lee para ordenar; NO apareció actualización de activity_ms en los caminos de aceptación de mensajes. Esto puede dejar los siete recientes ordenados por creación y no por uso real. Es un riesgo funcional no resuelto; requiere prueba negativa y diseño sin alteración regresiva del owner compartido.
- FaroV5ProductFirstDevActivity.kt @blob a6a91f5e2612d8b4fd8aaa45c1a1ae75826c6547: abre Session en onResume, cierra/revoca en onPause, reinstala SurfaceHost después de admisión asíncrona. Actualmente NO decide automáticamente el chat de cold start. Reentrada/resume, recreación y nuevo lanzamiento no son equivalentes.
- FaroV5ActiveChatScreen.kt @blob fe4c6f7ece0ff92593a233f2a290b60e19597d9e: saved draft se lee del owner; guardar borrador ES EXPLÍCITO (comando UI), editor no guardado vive sólo en memoria de pantalla. No afirmar protección de texto sin guardar tras kill; P0-01B protege primero borradores realmente confirmados.
- FaroV5V2CoreDevAuthority.kt @blob e34890db0812c3b30159f7cb1587c598e51ed24e: Session expone puertos Workspace/Timeline/Selection/Composer con raíz y generación verificadas. El archivo es COMPARTIDO con otros DEV, incluido W11; cambiarlo no está autorizado y requiere prueba de que W11 sigue semánticamente intacto.

## B2 — Delta exacto frente a V4.4 y V5 certificado
- La autoridad UX histórica V4.4 D-493 aprueba D08, pero NO autoriza copiar chat-main/SQLite/runtime ni los guards de navegación globales de V4.4. V5 ya posee dueño canónico y recibos de operaciones; reutilizarlo.
- Contraejemplo decisivo: chat A vacío antiguo seleccionado, chat B no archivado con actividad más reciente y mensajes. createAndSelect hoy REUTILIZA A; D08 exige crear C. Otra variante: B vacío y A antiguo con selección activa; D08 permite reutilizar sólo B. Ninguno es el caso simple T2 ya probado.
- Un onResume por cambio de ventana, permiso o retorno de fondo no es automáticamente un cold start de producto; si se ejecuta D08 en cada resume pueden proliferar conversaciones o cambiar el foco del usuario.
- El producto debe mantener exactamente una selección visible; sólo aceptar una selección confirmada por el owner. No confiar en rememberSaveable para identidad duradera, grant, review/Apply ni receipt.
- Reutilizar proyección siete recientes/fijados y comandos guardado explícito. Distinguir orden de actividad comprobado versus aproximación por fecha de creación; no presentar el segundo como aceptación del primero.

## B3 — Investigación externa, alternativas y elección provisional
- Android Developers, Save UI state in Compose: https://developer.android.com/develop/ui/compose/state-saving ; ADAPTAR sólo guardado ligero de estado de presentación, NO adoptar Bundle como base de autoridad del Chat ni persistir token/receipt.
- Android Developers, Save UI states: https://developer.android.com/topic/libraries/architecture/saving-states ; ADAPTAR separación de estado UI transitorio y fuente durable. Bajo matar proceso o recreación, releer Workspace canónico.
- Android Developers, Activity lifecycle: https://developer.android.com/guide/components/activities/activity-lifecycle ; ADAPTAR lifecycle/foreground y cancelación; NO persistir conversación ni ejecutar operaciones de base en onPause.
- Alternativa A: elegir último por la UI y llamar select() + createAndSelect(). DESCARTADA como cierre D08: dos mutaciones sin atomicidad entre lectura/evaluación/selección, activación intermedia visible, y createAndSelect puede reutilizar otro active vacío.
- Alternativa B: operación D08 única, idempotente y ATÓMICA en dueño Workspace, expuesta por puerto aislado a productFirstDev y disparada una sola vez por nuevo lanzamiento, bajo root lease/generation CAS. PREFERIDA CONDICIONAL; exige diseño de aislamiento para no cambiar comportamiento W11 y demostrar cronología activity_ms.
- Alternativa C: recrear Workspace/colección propia en Activity, o copiar V4.4 chat-main. RECHAZADA: doble autoridad, rompe receipts/ACL, contradice aislamiento DEV.
- No se incorporan bibliotecas, API pagas, modelos, permisos ni servicios; sólo patrones de Android validados y SQL/puertos existentes.

## B4 — Propuesta de implementación por sub-unidades, SIN READY
- Dividir P0-01B en (B1) admisión cold-start D08 bajo dueño y (B2) aceptación de recientes/fijados/draft tras navegación. B2 no reabre implementación de RECENT_LIMIT=7 ni cambia guardado explícito a autosave por inferencia.
- Semántica deseada B1: resolver más reciente NO ARCHIVADO por orden canónico de actividad con tie-break estable; empty únicamente si timeline.messages vacío + draft.text vacío + sin revisión pendiente. Si último es elegible, seleccionar/reutilizar exactamente ése; si no, crear UNO nuevo con receipt persistente. No rescatar vacío anterior aunque estuviera activo. Si snapshot, epoch o grant cambia, fail-closed; no segundo create tras UNKNOWN.
- No enganchar decisión de cold-start directamente a cada onResume; reentrada y rotación deben reaprovechar la selección canónica y el mismo root sin multiplicar chats. El control de intención de arranque debe ser de scope productFirstDev, no un comportamiento global de toda variante V5.
- El controlador de selección deberá utilizar operación de owner que preserve transaction/receipt/ABA, con idempotency key por intención confirmada; no usar dos mutaciones secuenciales para aparentar atomicidad.
- Rutas candidatas exactas de diseño B1 (NO APROBADAS):
  1. v5/kernel/contracts/src/main/kotlin/ar/com/faro/v5/kernel/contracts/ConversationWorkspace.kt
  2. v5/workspace/src/main/kotlin/ar/com/faro/v5/workspace/ConversationWorkspaceStore.kt
  3. v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevAuthority.kt
  4. v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFirstDevActivity.kt
  5. v5/workspace/src/test/kotlin/ar/com/faro/v5/workspace/ConversationColdStartPolicyTest.kt
  6. v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4P001BColdStartAndroidTest.kt
  7. .github/workflows/faro-v5-product-first-p001b-coldstart-android.yml
- Las rutas compartidas Workspace.kt / Store.kt / Authority.kt representan riesgo de superficie transversal. El diseño condicional deberá demostrar que la nueva operación está ausente/inaccesible en LEGACY_FEDERATED/W11 y que ni grants ni instalación/manifest/identidad de W11 cambian. Si no se demuestra, STOP y dividir scope; no dar READY a ciegas.
- El archivo UI FaroV5ShellNavigation.kt y ActiveChatScreen.kt NO se proponen editar en B1; sus rutas requieren nueva preauditoría si B2 detecta un defecto real. Un octavo archivo debe producir nuevo alcance, NO ampliación silenciosa.

## B5 — Auditoría adversarial y pruebas diferenciales NUEVAS (NO EJECUTADAS)
| Caso | Escenario y condición PASS / STOP |
| --- | --- |
| B01 | A antiguo vacío activo, B reciente con mensaje: cold start crea C y no reutiliza A, un solo receipt |
| B02 | A antiguo seleccionado, B más reciente no archivado realmente vacío: elige/reutiliza B exactamente; nunca crea C |
| B03 | Último chat con borrador GUARDADO no vacío: crea nueva conversación, al abrir el antiguo vuelve el borrador intacto |
| B04 | Archivado vacío antiguo y pin fijado: no rescatar archivado; el pin no falsea recencia; orden/tie-break estable |
| B05 | Abrir→pausa/reanudar→rotar→recrear Activity: no nuevas conversaciones salvo cold start legítimo, revalidar root/epoch |
| B06 | Dos aperturas solapadas, inyección de crash/receipt o ABA: una sola selección/creación confirmada o UNKNOWN fail-closed sin reintento a ciegas |
| B07 | Ocho recientes no fijados, dos fijados, Ver todos/Ocultar: sólo siete visibles, fijados fuera del cupo, sin duplicar IDs |
| B08 | Revisión pendiente, ACL revocada, error del reader, generación cambiada: no reutilizar ni filtrar snippets/draft, no crear con autoridad inválida |
| B09 | Enviar mensaje viejo y volver: validar que la cronología activity_ms realmente se actualiza o marcar FAIL de orden; no confundir createdAt con last activity |
| B10 | Borrador sin guardar + cierre abrupto: UI NO promete persistencia; borrador confirmado y receipt sí se recuperan desde Workspace |
- Pruebas propuestas: JVM del owner B01–B04/B06/B09 y nueva instrumentación Android API35 B02/B03/B05/B07/B08/B10. Numeración y exact count sólo se fijarán al emitir permiso READY; NO contar 10 pruebas ejecutadas.
- Puerta de salida B5 NO-GO hasta: (1) contrato atómico auditado con revisión y receipt, (2) ruta DEV para montar puerto sin modificar W11, (3) cronología activity_ms y orden real resueltos por diseño, (4) protocolo B1–B5 y guardia del SHA, (5) autorización humana de rutas exactas y READY docs-only posterior.
- Detener ante cuarto/extra archivo, dependencia nueva, automación, egress, producción, G15, W11, permisos de otros owners o fallos repetidos de CI. No ejecutar B6, CI ni B7 funcional en este turno.

## Estado y continuidad
RESULTADO: preauditoría diferencial escrita, delta y pruebas negativas preparados; **SIN READY** por riesgos de operación owner atómica, actividad real y ruta shared DEV/W11. P0-01A conserva B7 PASS scoped.
El siguiente turno debe cerrar los riesgos enumerados con investigación/diseño READ_ONLY o pedir autorización de implementación individual SOLO cuando scope y W11 hayan quedado resueltos. No repetir G0 14/14 ni P0-01A 6/6.
