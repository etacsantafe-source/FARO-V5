# Asuntos M4C — Radar contextual Chat · exact7 NO READY
Base funcional vigente 8afad756ec232037ad6481bc148625eea2a72afc, base documental c3abf0b1cdefa4f66c1afd37db74bb655c7b4ea3, guardia SUCCESS 51628710627, M4B2 B7 15/15 original en el mismo checkpoint documental. Inteligencia recomendada Sol media; lectura contextual en superficie existente, no núcleo. NO READY.

## B1
Completar conexión contextual en Chat: una acción explícita "Consultar Asuntos en Chat" sólo para Chat seleccionado y foreground, mostrar Radar contextual de W03 auténtico (seis IDs P0C, findings deduplicados, prioridad, fecha/observación/evidencia y cobertura PARTIAL), sin inventar disponibilidad de fuentes no montadas. No insertar al transcript, no IA, no Apply, no herencia automática de Inicio/Asuntos ni nueva raíz. No combinar escritura sintética M4B1/B2 con copia P0C; cobertura parcial y ausencia de esa raíz de escritura explícitas, sin afirmar cobertura global de todos los asuntos. Mantener Chat D13 limpio y sus Review, errores, recibos y herramientas existentes. Inicio congelado: no activar allí funciones nuevas.

## B2
P0C y M4A prueban lectura sellada/authenticidad, seis exactos y revocación. FaroV5ProductMatterRadarControls hoy supports sólo Home o Matter exacto. FaroV5ProductObjectiveRadarPort soporta Home exclusivamente. FaroV5ActiveChatScreen monetiza Producto sólo si no ProductVisual (no montar placeholder). FaroV5RadarPanel utiliza port, solicita gesto explícito y consume query, revalida parcial y descarta en lifecycle/dispose. FaroV5RadarReadCoordinator W03 facts dedup y rank; máximo4 Home, Chat no límite propio; el adaptador nuevo limitará presentación contextual a 4 con conteo de cobertura explícita sin cambiar coordinator. FaroV5SurfaceHost patrón ProductExpenseChatStartMount keyed ConversationId/lifetime/callback de destino. Activity sostiene workspaceReadPort canónico y radarLive por sesión, generation, foco y topResumed. Usar lectura seleccionada en worker antes/durante entrega y revalidación, sin resolver con write port ni retener datos tras cambio de Chat. Aparte, M4B2 15/15 demuestra Review/receipt en host Asuntos; no ampliar Apply a Chat. Cambios literales:
100644 blob 9040f14fe36f5431a188e6a1c70e7cb7969c9814	v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFirstDevActivity.kt
100644 blob 5fcd2fd9cb2d72dd3643183ff0a8d672c7c44328	v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductMatterRadarControls.kt
100644 blob daff4267faa890b09d1b0aa7e2ac4576e4a67228	v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ActiveChatScreen.kt
100644 blob 620c0f485af12ac62c5617c56493e6b84f137c69	v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5RadarPanels.kt
100644 blob a5366c4b80e09a511244f5e66e86585bf2083a76	v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5SurfaceHost.kt

## B3
Alternativa A, reutilizar port Home/permit o renderizar sin fuente: NO-GO; B, consultar root write o exportar todos los datos a Chat/IA: NO-GO; C, instancia de consulta W03 exclusiva de Chat, sujeto/canon seleccionado más lifetime y prueba física existente, acción visible explícita, elegida. Android lifecycle y recomposición deben cerrar recursos al salir; referencias ya verificadas https://developer.android.com/guide/components/activities/activity-lifecycle y https://developer.android.com/develop/ui/compose/lifecycle. No egress.

## B4
Unidad S4_PRODUCT_FIRST_ASUNTOS_M4C_CHAT_CONTEXT_DEV, exact7:
- v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductMatterRadarControls.kt
- v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFirstDevActivity.kt
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5SurfaceHost.kt
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ActiveChatScreen.kt
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5RadarPanels.kt
- v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4MatterM4CChatRadarAndroidTest.kt
- .github/workflows/faro-v5-product-first-asuntos-m4c-chat-radar-android.yml
- FaroV5ProductMatterRadarControls: modo Chat separado (exact Chat ID y callback IO current selection, sin exact Matter y sin Home), query bound a Chat seleccionado, token efímero, day/TTL, revalidate physical P0C sin otro permiso. Verificar snapshot canónico (no archivado, mismo ID y revisión/sesión de selección) antes y después de lectura, en cada revalidación, no hacer I/O bloqueante Main. Usar callbacks de destino/dispose y Activity revoke para invalidar ante cambio incluso si se vuelve pronto. Mantener Home y exact Matter intactos, no ampliar supports de las instancias previas. Query W03 actual, dedup/priority, max cuatro findings, conservar source status/overall PARTIAL. 
- Activity crea instancia independiente sólo cuando asset offered y Chat activo (sin elevar por asset); callback worker de Workspace actual readSnapshot, lifetime/foco/session; revoca en focus loss, topResumed loss, onPause, destroy y cierre. No utilizar Session.withExactProductMatterCreateWorkspace ni permiso write. SurfaceHost crea factory/lifetime por ConversationId, dispone al seleccionar/salir, monta sólo ProductFirst contextual. ActiveChatScreen llama dentro key(activeConversationId); no consulta sin evento, no placeholder ni navegación desde grant. RadarPanels añade parámetro/etiqueta contextual explícita y cobertura seis P0C read, no toca Home; fuente y consulta visible sólo durante live, expiración y botón cerrar.
- CI aislada, reutilizar fixtures existentes y productor de APK con hashes, no alterar exporter/Reality/Workspace/Finance/Inicio. No agregar otra ruta sin nuevo permiso. 

## B5
GO condicionado a guardia del D0+B7, autorización exact7 y READY separado. Android API35 100/200: Chat sin selección/no permiso no muestra findings ni hereda consulta Home/Asuntos; abrir Chat explícito, Consultar Asuntos en Chat, W03 fuente auténtica con evidencia y cobertura parcial, dedup y máximo4 ordenados, sin mutación ni mensajes automáticos. Salir/cambiar conversación/foco/recrear/pausa/cerrar consulta invalida y requiere gesto nuevo; pin/tamper/no asset deniega, no fuga de datos; comprobación bytes de P0C y escritura intactos; regresión diferencial Chat review/status/receipt y Home fuente exacta sólo si afectado. APK/device/local/pull SHA, XML originales y capturas, ambos font. No declarar prueba física ni global. M5 verificar integración completa y robustez de historial/recibos; M6 cierre; Inicio último. 
B6/B7 de M4C NOT_RUN. Writer RELEASED al publicar 4869.
