# FARO V5 · UX01-R2 · Herramientas contextuales en Chat, preauditoría B1–B5

Fecha: 2026-12-11 (Argentina). Unidad propuesta: `S4_PRODUCT_FIRST_UX01_R2_CHAT_CONTEXTUAL_TOOLS_DEV`.
**Estado: PREAUDIT_DOCUMENTED · NO_READY · NO_CODE · NO_NEW_TESTS.** Base inspeccionada: `df9aa94193aa97003aa9f3104a41c892acaf78c0`.
Objetivo observable: Chat en ProductFirst **menos técnico**, con timeline y compositor predominantes; Radar, recibo sintético de Cocina y entrada de gasto sólo aparecen tras un gesto explícito. No cambiar semántica de los motores. Esta ficha NO autoriza B6, G15, producción, IA, datos reales ni acceso a owners.

## B1 · V5 real, evidencia disponible y decisión humana
El usuario aprobó la simulación de FARO oscuro, minimalista, iconos con rótulos y Chat como centro. UX01-R1 está **B7 PASS DEV**: informe `docs/v5/FARO_UX01_R1_VISUAL_B7_PASS_20261210.md`, código `927f1cc7265857d0d4d4dfb168139f7cc8f8650d`, CI Android API35 `48698654786` intento 3 SUCCESS con V01–V08 **8/8**, prueba fría **1/1** y cuatro PNG reales; guardia final `48700723862` SUCCESS, writer RELEASED 4031, permiso BLOCKED. No reabrir los nueve casos ni P0 A–E salvo regresión del código afectado.

Inspección estructural exacta del HEAD:
- `FaroV5ActiveChatScreen.kt` líneas 251–266: timeline ocupa el `Box(weight(1f))`, pero se montan **siempre** `FaroV5RadarPanel(inChat=true)`, `FaroV5DevRecipeReceiptPeek(CHAT,id)` y `FaroV5ProductExpenseChatStart(id)` cuando el Chat es válido, antes del compositor. El bloque de Review canónica (267–381) se dibuja aparte y controla confirmación, rechazo y Apply mediante contexto, época, lifecycle e idempotencia. También hay consulta IA explícita condicionada a puerto (382+) y estados de editor/UNKNOWN. No ocultar el Review ni sus alertas.
- `FaroV5SurfaceHost.kt` define los mounts de recibos y gasto: devuelve sin dibujar cuando el mount no existe, liga `AndroidView` al destino actual, al Chat exacto cuando corresponde, y usa un `AtomicBoolean` invalidado en `onDispose`. La instalación ProductFirst aporta algunos de estos mounts únicamente si se ofrecieron datos DEV sintéticos.
- `FaroV5RadarPanels.kt`: el panel evalúa contexto soportado; sin fuente, si el host solicita presentarlo, dibuja `Radar / Sin fuentes habilitadas`; la consulta se inicia **sólo** al pulsar su botón. La consulta nativa se revoca al pausar/desmontar mediante `DisposableEffect`, y un resultado parcial caduca; en Chat hay `Cerrar consulta`.
- `FaroV5Theme.kt` expone `LocalFaroV5ProductVisual` con default `false`, habilitado por `FaroV5PresentationTheme` únicamente si `s4NavigationMode` y paquete exacto `ar.com.faro.alpha.productfirstdev` en `FaroV5SurfaceHost.install`. Permite un opt-in sin rutas de host extra ni cambios en W11.
- ProductFirst **no demuestra IA libre**: su Activity usa `EXPLICIT_CONSULT` y no instala `assistantTurnPort` en este host; por tanto la limpieza visual no debe simular respuestas.

Causa principal del ruido visual de R1: controles que son potencialmente correctos, pero están permanentemente montados en el árbol inferior del Chat (incluido Radar aun sin fuentes). Se busca un cambio de presentación **sin crear nueva autoridad**.

## B2 · Delta exacto propuesto y alcance de R2
**Ruta normal ProductFirst:** al abrir un Chat con ID canónico, se ve timeline, compositor, y a lo sumo **una acción discreta y accesible de «Herramientas del chat»**, inicialmente cerrada. No se muestran paneles Radar/recibo/Cocina/gasto por montar pantalla. Tras pulsar «Herramientas del chat» aparecen únicamente los componentes realmente ofrecidos por sus mounts existentes. En modo sin fuentes, Radar puede revelar «Sin fuentes habilitadas», nunca un falso estado saludable; el usuario debe pulsar «Consultar» para iniciar una lectura. Al cerrar, cambiar Chat, dejar el foreground o cambiar host, la divulgación es efímera; cualquier consulta iniciada debe ser cerrada/revocada de acuerdo con los contratos existentes. No se memorizan resultados de Radar fuera del Chat correspondiente.

**Panel de Review:** conservar su superficie canónica fuera del acordeón cuando hay propuesta pendiente; conservar errores, falta de autorización, conflictos del borrador y estado de recuperación visible y accionable. No ocultar Review, Approve, Apply, recibo real o UNKNOWN detrás de un gesto adicional no probado. El `FaroV5DevRecipeReceiptPeek` es **una herramienta sintética de lectura**, no el recibo canónico de Apply. No cambiar `assistantRequestMode`, envíos, draft, autorización ni cierres transaccionales.

**Aislamiento:** el acordeón será opt-in `LocalFaroV5ProductVisual.current` en `FaroV5ActiveChatScreen.kt`; hosts legados conservan los controles originales y los componentes `FaroV5RadarPanels`/`FaroV5SurfaceHost` quedan intactos. UX01-R2 resuelve el panel contextual con un gesto real; integrar herramientas a respuestas IA automáticas y ocultar paneles canónicos sería UX01-R3, NO implícito.

## B3 · Alternativas y decisión proporcional
1. **Elegida:** composición condicional efímera del bloque de herramientas dentro de la pantalla Chat existente y únicamente para ProductFirst. Estado `remember` ligado a `activeConversationId` y a la sesión; inicial `false`, no guardar en preferencias ni restaurar permisos, con indicación de expandido/contraído y mínimo táctil 48dp. Los 3 montajes actuales se crean solo al abrir el bloque, de manera que su cleanup Compose se active al cerrarlo. El código de Review se deja fuera del bloque sin variación.
2. **Descartada:** quitar Radar/recibo/gasto permanentemente (regresión funcional), navegar automáticamente a Finanzas/Asuntos al escribir una frase (nuevo contrato de autoridad), esconder Review/UNKNOWN y mover motores a nuevas pantallas (requiere R3).
3. **Alternativa si producto visual exige icono en compositor:** sólo si puede hacerse dentro del B4 y mantener semántica/permisos; si no, conservar fila delgada y posponer estética del control. No agregar dependencias ni nuevos servicios.

## B4 · Paquete único exacto CANDIDATO · NO PERMIT
Entradas: `activeConversationId`, los `CompositionLocal` y ports/owners **ya instalados**, su lifecycle actual y banderas de opt-in. Salidas: solo visibilidad/montaje efímero; consultas únicamente por gesto actual y callback original. Owner: Workspace/Radar/Finance9 siguen siendo dueños de datos, Compose nunca se vuelve owner. No se crea permiso nuevo al desplegar.

Tres rutas literales, máximo tres para R2:
1. `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ActiveChatScreen.kt` — disclosure ProductFirst, dejar fuera los estados y Review canónica; default legado intacto.
2. `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4UX01R2ContextualToolsAndroidTest.kt` — pruebas Android nuevas del delta de visibilidad y aislamiento.
3. `.github/workflows/faro-v5-product-first-ux01-r2-contextual-tools-android.yml` — CI focalizada API35, fuente 200%, sin Internet, XML/PNG originales, sha y APK.

**No son rutas autorizadas** ni existe READY de R2. Si se requieren cambios a `FaroV5RadarPanels.kt`, `FaroV5SurfaceHost.kt`, Activity ProductFirst, `FaroV5PlanReview.kt`, owners, permisos o tests fuera de B4, **STOP** y registrar un delta con consentimiento humano para el nuevo alcance. No usar permisos consumidos de R1 ni publicar B6 hasta nueva autorización literal para esta unidad y estas rutas.

## B5 · Amenazas de UX, seguridad y pruebas dirigidas (R2 de integración por ciclo de vida)
No es R1 puramente cosmético: montar/desmontar puertos implica efectos de lifecycle y revocación. **Clasificación R2**, aunque el cambio de código sea una sola ruta. Mínimo de verificación Android API35 con XML original por caso y capturas oscuras/clara para comparación. Pruebas nominales propuestas, ajustar fixtures dentro del B4 sin fingir cobertura:
- **C01** ProductFirst Chat READY se abre con timeline/compositor y herramientas inicialmente ocultas; no se produce consulta Radar ni se crea owner.
- **C02** Abrir el único control «Herramientas del chat» revela opciones realmente disponibles; cerrarlo retira controles sin mutar Workspace.
- **C03** Radar sin fuente no presenta falso verde/calmo ni importe; lectura iniciada únicamente por botón de consulta.
- **C04** Consulta Radar con fuente DEV autorizada: al cerrar disclosure, cambiar Chat o pausar se revoca y no filtra datos en otro Chat. Si no hay fixture autorizada para esto, NOT_RUN y STOP para el certificado global.
- **C05** Recibo sintético de Cocina sólo se abre tras gesto, en el Chat esperado y mientras destino vivo; no copiar recibo a otro Chat.
- **C06** Entrada de gasto se monta sólo al desplegar; no manda Apply/pago ni persiste sin el consentimiento del owner y sin origen sintético.
- **C07** Review pendiente y estados inciertos siguen visibles aunque Herramientas esté cerrado; no hay confirmación/Apply automática y contexto no se reusa tras cambio de chat.
- **C08** Pantalla chica/fuente 200%/IME + tema oscuro/claro: control accesible, sin tapar Enviar ni navegación, sin fuente ficticia ni Chat duplicado.

Negativos: doble toque, rotación, retorno desde Inicio, abrir/cerrar repetidamente, estados Unbound/Failed, revocación de foco, ID de Chat incorrecto. Generar capturas **auténticas** Chat con herramientas cerradas/abiertas en modo oscuro/claro, y XML JUnit originales por SHA exacto; conservar log de intentos rojos. No repetir P0 completo si ningún caso afectado cambió; ejecutar regresión mínima de R1/Review/Radar sensible al montaje. Requisito de cierre: B1–B5 VERIFICADOS y guardia documental SUCCESS, READY exacto separado tras autorización humana, B6 `FARO-UNIT:S4_PRODUCT_FIRST_UX01_R2_CHAT_CONTEXTUAL_TOOLS_DEV`, CI exacta, B7 independiente y writer RELEASED. G15/TalkBack hablado siguen NOT_RUN.

## Continuidad
**PRÓXIMO PASO:** auditoría final de los 3 literales y autorización humana expresa de la unidad exacta; luego Dot puede encadenar READY → B6 → CI → B7 sin microaprobaciones dentro de límites. No programar Auto/Noche ni prometer trabajo de Dot fuera de un turno iniciado por la persona. Este documento es una preauditoría, **no un resultado funcional**.
