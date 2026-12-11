# FARO V5 · UX01-R2 · Chat acotado a capacidades reales · B1–B5

Fecha: 2026-12-11 (Argentina). Unidad funcional CANDIDATA: `S4_PRODUCT_FIRST_UX01_R2_CHAT_CONTEXTUAL_TOOLS_DEV`.
**Estado: PREAUDIT_SCOPED_DOCUMENTED · NO_READY · NO_B6 · NO_B7.**
Base verificada para esta ficha: `a323f9a0f165f7a50715bfc3f822e7a79f55a062`, rama `work/s3-night-20261102`. Esta ficha sustituye la propuesta de comportamiento demasiado amplia de `FARO_UX01_R2_CONTEXTUAL_CHAT_TOOLS_B1_B5_NO_READY_20261211.md`, conservada como histórico, y aplica la decisión humana «R2 acotado a lo disponible».
**Esta ficha no concede consentimiento literal para programar ni permiso READY.**

## B1 · Evidencia V5 actual y objetivo

UX01-R1 está cerrado únicamente en DEV con 8/8 pruebas visuales y 1/1 recuperación fría Android API35, XML/capturas reales en run `48698654786` intento 3 y guardia `48700723862` SUCCESS. Checkpoint R1 `df9aa94193aa97003aa9f3104a41c892acaf78c0`. P0 A–E: 21/21 DEV originales; NO repetir sin regresión directamente afectada.

En `FaroV5ActiveChatScreen.kt`, la zona bajo el timeline monta de manera incondicional `FaroV5RadarPanel(inChat = true)`, `FaroV5DevRecipeReceiptPeek(CHAT, id)` y `FaroV5ProductExpenseChatStart(id)` (bloque que hoy ronda líneas 262–266). Después se dibuja separadamente la Review canónica con aprobación, rechazo, Apply y estados inciertos. `LocalFaroV5ProductVisual` es un opt-in de presentación ya existente, por defecto false, habilitado únicamente por el host ProductFirst DEV.

Diagnóstico de montaje: Radar autorizado con datos se consulta desde **Inicio** en ProductFirst; no hay fuente Radar disponible para Chat ProductFirst. El host tampoco suministra un mount de recibo sintético de Cocina en Chat. En cambio, la entrada de gasto sintético y sus avisos sí están disponibles y no pueden ocultarse sin introducir una regresión. Objetivo probado por el usuario: Chat despejado y confiable, sin mostrar «Radar / Sin fuentes habilitadas» al entrar; conservar toda acción y alerta real.

## B2 · Delta concreto sobre V5, no sobre V4.4

En Chat ProductFirst DEV con conversación activa, **no montar el panel Radar en Chat**. Mantener el Radar en Inicio con su consulta explícita original, sin falsear fuentes, estados ni lectura. No agregar acceso a recibos de Cocina que no está instalado y no declarar recibo de Cocina certificado. Mantener el montaje actual de gasto sintético, los errores y las notificaciones del módulo **siempre visibles**. Mantener Review canónica, contextos, incertidumbre, errores de borrador y botones de acción fuera de cualquier panel condicional. No agregar acordeón ni esconder controles, porque las herramientas originalmente propuestas no están disponibles con las mismas garantías.

El opt-in `LocalFaroV5ProductVisual.current` determina solo esta decisión de montaje; otros hosts siguen mostrando su Radar Chat previo. La implementación no modifica `FaroV5RadarPanels.kt`, `FaroV5SurfaceHost.kt`, Activity, owners, SQL16, autorizaciones, política de egress, IA ni Apply. No se altera el `assistantRequestMode` ni se simulan respuestas de FARO.

## B3 · Alternativas y decisión proporcional

Se elige una condición de composición dentro de la pantalla Chat existente: omitir solamente `FaroV5RadarPanel(inChat = true)` bajo opt-in ProductFirst; conservar exactamente el resto de montajes y señales. La alternativa de un acordeón completo se rechaza porque ocultaría avisos de gasto y podría sugerir recibos/Radar con datos inexistentes. El traslado de funciones a Chat, nuevas fuentes, autoridad y puertos pertenece a otra unidad R2-B, sin permiso por herencia. Riesgo conservador **R2**: un cambio de montaje implica verificar lifecycle, foco e identidad de Chat aunque el código sea visualmente pequeño.

## B4 · Paquete candidato EXACTO y límites de autoridad

**No existe READY ni autorización literal nueva para este paquete acotado.** Después de revisar esta ficha, se deberá obtener consentimiento humano exacto, certificar guardia documental SUCCESS, publicar READY en un commit sólo documental, ejecutar preflight y adquirir writer CAS antes de B6.

Tres rutas literales máximas para B6, no ampliables automáticamente:

1. `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ActiveChatScreen.kt` — omitir únicamente el montaje permanente de Radar Chat en ProductFirst; conservar gasto/avisos/Review/mensajes.
2. `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4UX01R2ContextualToolsAndroidTest.kt` — pruebas Android nuevas de regresión de las capacidades efectivamente ofrecidas.
3. `.github/workflows/faro-v5-product-first-ux01-r2-contextual-tools-android.yml` — CI dirigida Android API35 con XML, PNG originales y APK SHA vinculados al código probado.

Entradas: conversación canónica activa y opt-in ProductFirst existentes. Salida: Chat sin panel Radar sin fuente; ningún nuevo IO, Apply, guardado, owner, permiso ni integración. Workspace/Radar/Finance siguen siendo owners de datos. Cualquier cuarta ruta, fixture no permitido, cambio de host/puerto o requisito de ocultar avisos impone STOP y autorización independiente.

## B5 · Adversarial, aceptación y límites de prueba

Matriz propuesta, **ningún caso ejecutado por esta ficha**:

- **C01**: Chat ProductFirst con conversación activa muestra timeline y compositor, sin Radar «Sin fuentes habilitadas» por defecto.
- **C02**: Inicio conserva control de consulta Radar y su semántica de fuente ausente; entrar a Chat no dispara consulta.
- **C03**: entrada de gasto sintético, avisos, errores y rechazos ya existentes siguen visibles y no inician pago/Apply.
- **C04**: Review canónica pendiente y UNKNOWN/RecoveryRequired continúan visibles; ausencia de disparo automático (si no hay fixture verificable dentro de B4: NOT_RUN, no PASS).
- **C05**: al cambiar de conversación no se filtran componentes ni avisos a otro Chat; sin consultas Radar nuevas.
- **C06**: un host no ProductFirst conserva su montaje Radar Chat; la decisión de visualización no concede permisos.
- **C07**: oscuro/claro, pantalla compacta y fuente 200%, IME abierto: Enviar, navegación y errores no quedan cubiertos.
- **C08**: sin fuentes, sin Internet, doble apertura y retorno desde Inicio: ningún falso estado sano, ningún segundo Apply ni acción IA.

CI: emulador Android API35 con datos DEV sintéticos, XML JUnit originales por caso, capturas reales Chat claro/oscuro y controles relevantes, dispositivo y APK SHA exactos, prueba de permiso de Internet y evidencia de eventual RED_FIX. Reusar los resultados R1 y P0 no afectados; ejecutar solo regresión ligada al cambio de montaje.

**Fuera de alcance / NOT_RUN aunque esta unidad alcance PASS:** Radar con datos autorizados en Chat, recibos Cocina en Chat, plegado de gasto, IA libre, G15/TalkBack físico, producción y aceptación global. No inventar fixtures ni reemplazar prueba Android por una captura simulada. Si C02, C03, C04, C06 u otros no son instrumentables desde estas tres rutas, marcar honestamente NOT_RUN y no emitir B7 global de R2.

## Continuidad y STOP

Para avanzar: 1) guardia documental del SHA exacto y writer RELEASED; 2) consentimiento humano literal para estas tres rutas y comportamiento acotado; 3) READY independiente; 4) B6 con preflight; 5) API35, XML/PNG; 6) B7 y checkpoint writer RELEASED. El presente commit es **documentación, no una implementación ni una prueba ejecutada**. No tocar G15, W11, P0, Apply, SQL16, IA, pagos, producción ni Auto/Noche.
