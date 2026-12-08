# FARO V5 · Producto Primero Fase 2 · P0-01A Chat primer uso — B1–B5 diferencial

Fecha: 2026-12-08 (Argentina). Baseline exacto: `5bdf24c9d93583c90b335f1b51135eb522f89274`. Unidad de preauditoría `S4_PRODUCT_FIRST_F2_P001A_CHAT_FIRST_USE_ENTRY_DEV`. **Estado: PREAUDIT_DOCUMENTED_NO_READY; B6 NOT_RUN; B7 NOT_RUN; G15 NO_TOUCH.** Hito P0-01 completo NO cerrado.

## B1 — Hallazgo del producto con evidencia verificable del HEAD

- G0 terminó **14/14 Android API35**, commit funcional `fe2c6f1dda54d8cb7ca143d3ae2fa90e163f7cbf`, CI `48117897806` SUCCESS, guardia documental final `48120030692` SUCCESS y checkpoint `5bdf24c9`. **No repetir esas pruebas**; el launcher de producto Chat-first ya existe y está certificado **sólo en DEV**.
- `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ShellNavigation.kt`, blob `4e22f166e308d1d21c55dfedd1c6547862e92183`, `FaroV5ShellScaffold` líneas 269–288 proyecta Workspace canónico; líneas 357–403 `selectChat` usa `ConversationWorkspaceSelectionPort.createAndSelect`, clave de idempotencia y resultado `Saved/Stale/uncertain`. Líneas 507–524 presentan `FaroV5ActiveChatScreen` si Timeline disponible aunque la conversación activa sea NULL. Líneas 703–719 ofrecen **"Nuevo chat" únicamente en el PIE DEL DRAWER** y lo habilitan si Workspace está confirmado.
- `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ActiveChatScreen.kt`, blob `fe4c6f7ece0ff92593a233f2a290b60e19597d9e`, líneas 420–426: el composer necesita `activeConversationId != null` además de `composerPort`; con una raíz G0 nueva no hay editor hasta seleccionar/crear chat. No es una falla de almacenamiento ni de permisos.
- Test G0 `S4G0ProductFirstHostAndroidTest.g0T04ConversationPersistsAfterHostRecreation`, fuente blob `88e4eced21dafa3817c99bd9c19f0cbd99ea402a` líneas 70–85, **debe abrir menú y pulsar `Crear una conversación nueva`** antes de editar. La iteración anterior `48114539014` quedó 13/14 por asumir que había editor en Workspace vacío; se corrigió y cerró en 14/14, sin error actual de G0. Esta es evidencia real del hueco de descubribilidad del primer uso.
- La decisión humana vigente P00-D02/D04/D05/D07/D08, fuente `docs/v5/FARO_S4_P00_DECISION_AUTHORITY_MATRIX_20261112.md` blob `09d47f8a5c2ed5f02a97a4b1c68aec50ffd5ea41`, exige Chat landing, drawer sin fila Chat duplicada, hasta siete recientes, fijados fuera del cupo y regla exacta de cold-start. P06 U01/U02/U07 y UX01–UX08/UX22, fuente blob `c347360157a14bea7e6a3c5571ef1903be3ecb3c`, define experiencia visual sobria y accesible. **P00-D08 de selección/reutilización automática aún no fue certificado para el nuevo producto**; NO convertir este paso de entrada en cierre pleno de D08.
- El permiso en HEAD está `BLOCKED` con `paths: []` y writer inicialmente `RELEASED` época 3645. W11 instalado/G15 sin cambios; no usar datos previos.

## B2 — Comparación V4.4 y reutilización sin reabrir G0

La experiencia V4.4 y P00-D08 prometen volver a la conversación pertinente o a una nueva elegible, sin forzar al usuario a descubrir un botón técnico. V5 ya tiene owner/Workspace y drawer, y G0 tiene Chat directo; la diferencia es **interfaz de estado vacío y acción visible**, más la regla D08 de arranque por resolver. No copiar la lógica V4.4 de bloqueo global, ni modificar G0 para falsear el resultado de las pruebas previas. No crear un segundo composer, router, ID o almacén.

## B3 — Investigación de patrones y decisión verificable

Fuentes primarias verificadas el 2026-12-08:
- https://developer.android.com/develop/ui/compose/accessibility/semantics — **ADAPTAR** acciones con semántica de botón, texto, estado habilitado y foco accesible; los tests de semántica no equivalen a experiencia real TalkBack.
- https://developer.android.com/develop/ui/compose/state-saving — **ADAPTAR** sólo estado transitorio de UI; la selección, mensajes y drafts válidos deben venir de Workspace/owner. `rememberSaveable` no devuelve grants.
- https://developer.android.com/develop/ui/compose/system/insets-ui y https://developer.android.com/develop/ui/compose/system/setup-e2e — **REFERENCIA** para teclado IME y barras del sistema en la validación, sin tocar el soporte `imePadding` ya presente sin defecto demostrado.

Opciones contrastadas:
1. Añadir acción contextual principal **"Empezar una conversación"** cuando `Workspace.Ready` pero `activeConversationId == null`; invoca `selectChat(true)` ya existente. **ELEGIDA para P0-01A**: cambio acotado a presentación, acción humana explícita, fail-closed, sin duplicar writer/owner ni tocar Activity G0.
2. Auto-crear conversación en cada arranque o reanudación de G0: **RECHAZADA** por riesgo de múltiples vacíos y ambigüedad de commit tras crash; no satisface D08 tal como fue aprobado.
3. Resolver ya **el algoritmo D08** (selección de vacío elegible, creación sólo cuando corresponde) en el Activity/owner: **DIFERIDA a P0-01B** con pruebas de crash/idempotencia y auditoría de ese seam. Esta decisión de aplazar la implementación NO revoca D08 ni supone que su comportamiento esté cumplido.
4. Copiar Activity W11, insertar botón de debugging o activar IA: **RECHAZADA**.

## B4 — Contrato P0-01A, mínima diferencia futura, no permiso

- Estado vacío visible **sólo en Chat** cuando la lectura canónica Workspace está `Ready` sin conversación activa. Mostrar título humano, descripción local honesta y **un** CTA accesible `Empezar una conversación`, que reutiliza la acción `selectChat(true)` desde Shell. También conservar `Nuevo chat` en pie del drawer por P00-D04, sin nuevo acceso permanente a Chat ni barra inferior. El doble acceso al acto de creación es contextual, no un segundo destino de navegación.
- Si `Workspace Loading/Failed/Unbound`, si `selectionPort == null`, o si selección `busy/uncertain`, NO habilitar CTA ni inventar conversación; mostrar carga/indisponibilidad, evitar retry ciego o mostrar una pantalla con editor falso.
- Al confirmar el owner `Saved`, mostrar el único Chat seleccionado y el composer local, sin emitir IA, Review ni Apply. `Stale` presenta estado canónico para revisión; timeout/error incierto no dispara segundo create.
- Mantener sin cambios G0 `FaroV5ProductFirstDevActivity.kt`, `FaroV5V2CoreDevAuthority.kt`, Gradle/manifest, sourceSet inicial `productFirstG0AndroidTest`. **Tres rutas exactas CANDIDATAS (NO READY)**:
  1. `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ShellNavigation.kt` — estado vacío y acción contextual, guardas fail-closed.
  2. `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4P001AChatFirstUseAndroidTest.kt` — casos NUEVOS P0C-A01..A06.
  3. `.github/workflows/faro-v5-product-first-p001a-chat-android.yml` — compilar variant aislada productFirstDev, API35, comprobar sólo XML de casos P0C-A, scope/permiso/preflight SHA exacto y artifacts. Sin cambiar CI G0 ni repetir su suite completa.
- Si se necesita un cuarto archivo, prueba de compatibilidad o modificar owner/Activity para cumplir UX, STOP; documentar delta y nuevo permiso literal, no ampliar automáticamente.

## B5 — Auditoría adversarial y nueva evidencia obligatoria

| Caso nuevo propuesto, NO EJECUTADO | Criterio binario |
| --- | --- |
| P0C-A01 primer arranque Workspace vacío y verificado | Chat landing con CTA visible fuera del drawer, un único botón de primera acción, sin composer ficticio, sin actividad DEV |
| P0C-A02 CTA habilitado tras Ready y gesto explícito | `createAndSelect` genera exactamente una conversación con ID canónico, aparece editor real y mensaje local se puede enviar |
| P0C-A03 doble tap / solicitud concurrente | `selectionBusy` inhibe segunda escritura; revisión de número de conversaciones, no sólo color del botón |
| P0C-A04 Workspace fallido, port ausente o grant revocado | CTA no escribe, presenta indisponibilidad, no filtra datos anteriores, no reemite permiso |
| P0C-A05 cambio Inicio→Chat, rotación, background y retorno | No crea otra conversación por navegar/reanudar, no revive token/grant de Search; conservar selección real |
| P0C-A06 200% fuente / IME / modo oscuro-claro | CTA accesible, no tapado, lectura de pantalla legible; semántica automatizada + screenshot/inspección focalizada, NO declarar TalkBack real sin escuchar |

Seguridad: ninguna lectura Finance/Objetivos/Asuntos extra por estar en Chat; ni HTTP/pagos/stock/Apply, ni data G15. No repetir G0-T01..T09/G0-S01..S05, W10B/C o W11-A. Verificar regresión **focalizada** de invocación común `FaroV5ShellScaffold` sobre productFirstDev; no romper la rama legacy porque el estado nuevo está condicionado a `s4NavigationMode`.

## Salida, aceptación y unidad siguiente

**P0-01A es un corte PRODUCT-FIRST nuevo, NO cierre de P0-01 completo.** Después de su B7, P0-01B debe verificar D08 coldstart exacto (vacío elegible, archivado, crash/doble arranque), fijados+7 recientes/expandir, drafts entre módulos y proceso, accesibilidad real, diseño oscuro/claros y aceptación humana. Este documento no reabre estados G0 ni cambia autorización W11-B.

Para B6 P0-01A: decisión humana explícita de implementar este scope de **tres rutas**, guardia SUCCESS de preauditoría, `FARO_PROTOCOL_WORK_PERMIT.json` en commit **separado** READY para la misma unidad y las tres rutas exactas, preflight del padre, writer CAS, CI nueva con XML originales y B7 independiente. Hasta entonces: **PERMIT BLOCKED**, B6/B7 NOT_RUN, G15 NO_TOUCH, V2 productiva/Auto/Noche OFF.
