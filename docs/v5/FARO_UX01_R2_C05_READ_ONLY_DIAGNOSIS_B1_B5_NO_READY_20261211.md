# FARO V5 — UX01-R2 C05 · Diagnóstico READ_ONLY y propuesta B1–B5 sin READY

Fecha de investigación: 2026-12-11 (Argentina). Unidad: `S4_PRODUCT_FIRST_UX01_R2_CHAT_CONTEXTUAL_TOOLS_DEV`.
Rama: `work/s3-night-20261102`. Checkpoint de partida: `7da8152fd6a70d68ceed1f2c260eb78c94c043a7`.
Commit funcional todavía no certificado: `142ccd86570ae155f880691a71b7de534ff50520`.
Esta ficha **no autoriza nuevos cambios funcionales** ni emite READY. La permisión actual continúa **BLOCKED** y B7 = RED_FIX/STOP.

## B1 — Evidencia original y localización del síntoma

- Prueba Android API35 original en corrida `48775908630`, intento 3, artefacto `16518879870`, SHA-256 del ZIP `ae269d2f513296ba92a2774490db02ad0e712e81b3fc71d8e205dad96064924c`.
- XML JUnit original SHA-256 `f32d33c002da8efefb8097f25548e107de2ff29978c74360b33420f500d5489a`: 8 casos, 7 PASS, 1 FAIL (C05), 0 skipped/errors. C07 y las cuatro capturas reales pasaron en intento 3. No se repiten las pruebas previas.
- C05 en `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4UX01R2ContextualToolsAndroidTest.kt`, líneas 159–171, comienza con `prepareChat()`, guarda el `activeConversationId`, pulsa «Crear una conversación nueva» y **exige** en línea 165 `snapshot().activeConversationId != first` en 45 s. NO inserta mensaje ni guarda borrador ni verifica que el chat previo estuviera ocupado antes del click.
- Implementación ProductFirst real: `FaroV5ProductFirstDevActivity.kt` liga `opened.selectionPort` al Shell; `FaroV5ShellNavigation.kt` líneas 375–420, el botón invoca `selectionPort.createAndSelect` y solo usa resultado `Saved` como éxito, sin fabricar ID optimista. `FaroV5V2CoreDevAuthority.kt` líneas 401–417, delega la creación ProductFirst a `workspace.createProductChat(..., productFence)` bajo `FaroV5ActiveChatSelectionSession` y el gate de writes.
- **Contrato Workspace real:** `v5/workspace/src/main/kotlin/ar/com/faro/v5/workspace/ConversationWorkspaceStore.kt` líneas 1600–1609 y 1684–1736. `create(..., selectOnCreate=true)` conserva comportamiento V4.4: si el chat activo está sin archivar, sin Review pendiente, con borrador vacío y timeline vacío, registra recibo idempotente y devuelve `WorkspaceWriteResult.Committed(readCurrent(), before.revision, false, false)` sin insertar ni seleccionar otro ID (líneas 1708–1718). Si el chat NO cumple estas condiciones, inserta otro con ID solicitado y actualiza el activo (líneas 1720–1735).
- Se ejecutaron **cinco comprobaciones estáticas PASS** sobre los blobs exactos: guardia de reutilización del Workspace; vía de inserción de conversación no vacía; C05 exige ID nuevo; C05 no manda mensajes; workflow incluye el test y admite el path literal. Blob Workspace `71575df573d807238c08f5a45a8096c7dac9eb0e`; test `066d4a5de8af892cef08a4db3e067e31b919dc7c`; workflow `bcd3e53534a4298e1b97090a4849c38973bc8ddd`.

## B2 — Diagnóstico diferencial y certidumbre

**Defecto del test confirmado por inspección:** C05 exige un ID diferente sin establecer la precondición de que el chat anterior tenga contenido. Este requerimiento contradice la semántica canónica prevista de reutilizar un chat vacío, y por sí solo hace C05 susceptible de FAIL con un resultado legítimo del Workspace.

**Hipótesis fuerte, aún no probada dinámicamente:** la conversación del test estaba vacía y Workspace devolvió exitosamente `Saved` con el mismo ID. El XML original registra solo timeout, no `before.workspace.conversations`, contenido de draft/timeline, respuesta exacta de `createAndSelect` ni snackbar. Por eso NO se afirma que esa fue la respuesta real de la ejecución. Alternativas por descartar: resultado Stale/Rejected, fallo del gate, excepción/estado `selectionUncertain`, selección no disponible, o actividad reinstalada.

Esto **no demuestra** un bug de navegación ni justifica cambiar la implementación del Workspace. No atribuir el fallo a Radar: C01–C04/C06–C08 PASARON en el mismo intento.

## B3 — Corrección más acotada y alternativas rechazadas

**Propuesta preferida (solo test, sin motor):** sustituir C05 por aceptación de dos escenarios en la sesión ProductFirst real:
1. Desde chat canónico vacío, tocar «Nuevo chat» y comprobar que **puede conservar** el mismo ID y no aumentar filas; confirmar UI legible y Radar ausente. Es necesario verificar explícitamente el estado vacío o preparar un fixture determinista. No tomar `same id` por sí solo como PASS de operación: comprobar que el control actuó y que no hubo fallo/estado incierto.
2. Enviar un mensaje local original por el compositor en el emulador, comprobarlo desde la lectura canónica de timeline, tocar nuevamente «Nuevo chat» y exigir nuevo ID persistente/segunda fila; verificar compositor listo, Review/avisos no ocultados y Radar ausente. En ProductFirst `EXPLICIT_CONSULT` no despachar IA ni movimientos.
3. Comprobar el ID elegido tras volver a Inicio/Chat y reabrir: no reusar un snapshot congelado ni un ID optimista de Compose.
4. Recopilar XML original C01–C08, capturas oscuras/claras reales, API35, fuente 200%, teclado y modo offline. C07 ya superó esta cobertura; correr la suite acotada porque C05 cambió y B7 requiere conjunto completo.

**Antes del cambio,** precisar la precondición usando diagnóstico READ_ONLY del owner/Workspace real (registro de snapshot, borrador, timeline, respuesta y snackbar) en un emulador disposable, o aceptar explícitamente la propuesta de test con instrumentación mínima en la ruta permitida. NO modificar navegación ni owner para satisfacer una expectativa inválida.

**Descartado:** forzar que cada click cree un ID distinto cambiando `ConversationWorkspaceStore.kt` (cuarta ruta, vulnera paridad V4.4); inyectar `Saved` sintético para enmascarar el owner; elevar C05 a PASS sin nueva CI; tocar IA/Apply/Finanzas/G15/W11/producción/Auto/Noche.

## B4 — Límite literal y permisos

Única ruta funcional propuesta para eventual RED_FIX2: `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4UX01R2ContextualToolsAndroidTest.kt`.
Esa ruta pertenece a las **tres autorizadas originalmente** para UX01-R2; no requiere nueva ruta. El workflow actual ya incluye esa ruta en `paths` y acepta un único archivo listado en un nuevo permit. Ningún cambio al archivo de Chat, navegación, Workspace, Activity ni workflow es necesario según el análisis estático.

El protocolo actual sigue `BLOCKED`, B7 anterior `RED_FIX` de `142ccd86`. Para cualquier B6 adicional, exigir autorización aplicable y **nuevo READY documental separado después de guardia SUCCESS**, owner CAS sin otro escritor y preflight del protocolo. En este turno NO se emite READY ni se cambia código.

## B5 — Pruebas y criterios de cierre

- El test corregido debe demostrar diferencia entre chat vacío reutilizado y chat con mensaje real, sin inventar selección; idempotencia y autoría canónica.
- Android API35 compilación y C01–C08, XML originales sin fallos, cuatro PNG originales, fuente 2.0, modo offline, IME y tema claro/oscuro; hashes reproducibles.
- Guardia de protocolo para SHA exacto; auditoría B7 independiente con evidencia original; checkpoint final, permiso BLOCKED y writer RELEASED.
- NO declarar PASS de R2 con el diagnóstico estático. No duplicar pruebas R1/P0 históricas ni alterar G15.
- Si las pruebas con chat no vacío también fallan, STOP antes de cualquier cambio de `FaroV5ShellNavigation.kt`, `FaroV5V2CoreDevAuthority.kt` o `ConversationWorkspaceStore.kt`; esos archivos no están en B4 y necesitarían nuevo alcance humano.

## Estado del turno

Diagnóstico READ_ONLY completado; hallazgo de premisa de test **VERIFICADO por código**, ejecución real del owner **NO_VERIFICADA**, CI Android última **7/8 RED_FIX**, nuevo código **NOT_RUN**. Writer y guardia del checkpoint documental se validarán separadamente después del commit; esta ficha no presume su éxito.
