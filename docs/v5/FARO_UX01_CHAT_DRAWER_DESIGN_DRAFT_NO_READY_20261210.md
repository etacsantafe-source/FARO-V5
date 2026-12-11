# FARO V5 · UX-01 · Chat y drawer — diagnóstico y propuesta de producto

Fecha: 2026-12-10 (Argentina). Estado: **DIRECCIÓN VISUAL GENERAL APROBADA POR EL USUARIO · CONTRATOS FINOS PENDIENTES · NO READY**. Unidad documental: `UX01_CHAT_DRAWER_DISCOVERY_DOC_ONLY`. Base inicial V5 `06e71d740623196239f458fdc7b7592926d6bca7`, P0 A–E PASS independiente **DEV**, pero P0 no es aceptación física ni producto listo. No autoriza B6, nuevos permisos, instalación G15, IA remota ni cambios de código.

## 0. Aprobación visual humana — simulación integral FARO V5 (2026-12-10)

El usuario vio una **simulación visual integral** de FARO en esta conversación (drawer, Chat, Inicio, Finanzas, Objetivos, Asuntos y SmartCompra) y respondió literalmente **«Me gusta!»**. Se registra **aprobación de la estética general y del concepto de experiencia unificada**, sin elevar automáticamente las etiquetas, cifras, acciones o composiciones particulares del arte conceptual a requisitos funcionales.

**Dirección aprobada para UX-01 y siguientes:** interfaz predominantemente oscura, sobria, moderna y minimalista; iconos representativos + texto; separadores discretos, acento violeta comedido, tarjetas legibles, buen espaciado, navegación lateral y experiencias coherentes en todas las superficies. Chat es la puerta de entrada cotidiana y los datos y herramientas deben revelarse progresivamente. Conservar tema claro disponible y accesibilidad. El **diseño del Chat** y el **drawer** se trabajan sobre el lenguaje visual común; no copiar arte ficticio como si fuera una captura del APK.

**Correcciones obligatorias antes de implementar el mockup:** la imagen ilustrativa tiene una fila `Chat` en el drawer, que **contradice P00-D04/U07 aprobados: Chat es landing y NO fila duplicada**; por lo tanto eliminarla. El gráfico compacto de Finanzas del collage es una simplificación ilustrativa: el contrato aprobado U03/U06 sigue siendo **12 meses (M-6 a M+5), cero visible y negativos solo bajo cero en rojo**, con origen/certidumbre y monedas separados. Las cifras, saludos, metas, avisos y respuestas IA mostrados son ficticios y **NO** constituyen evidencia de datos reales, conexiones, IA en ProductFirst o autorización para egress. SmartCompra conserva Cocina como subsección, no crea otra raíz.

La aprobación visual **no autoriza código, READY, G15, producción, operaciones reales, IA o API paga**. Cualquier decisión de interacción aún pendiente en §5 (autosave, respuesta IA, contextualidad, título exacto, comportamiento sensible) requiere análisis proporcional, consentimiento y aceptación específicos. No rehacer el drawer ya aprobado, sino trasladar su esquema vigente a esta estética.

## 1. Decisiones V5 vigentes y no reabiertas
Fuentes: `FARO_S4_P00_DECISION_AUTHORITY_MATRIX_20261112.md` D02–D08, D10–D11; `FARO_S4_P06_FINAL_UX_SPEC_20261113.md` U01/U02/U07; `FARO_V5_PROTOCOL_ADAPTATIVO_V1_20261210.md`. **Chat abre primero**, drawer como navegación principal, **no barra inferior ni fila Chat duplicada**, búsqueda única global en cabecera, Inicio/Finanzas/Objetivos/Asuntos/SmartCompra, Herramientas desplegable con Guardados/Actividad/Avisos, fijados separados de hasta siete recientes, archivados recuperables, Nuevo chat y Ajustes en pie. Oscuro sobrio con tema claro accesible, 48dp, 200% fuente. `La IA piensa, FARO ejecuta`; enviar mensaje no aplica ninguna operación.

Ninguna modificación de V4.4 es necesaria; la referencia de trabajo es la implementación y las decisiones **V5**. No equiparar entrega DEV con uso cotidiano.

## 2. Inspección del código real V5 a este SHA (sin render visual)
- `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ShellNavigation.kt`: top bar muestra literalmente `Chat` como título y lupa global; drawer modal o permanente tiene raíces, Herramientas y grupos Fijados/Recientes/archivados. **Las NavigationDrawerItem primarias actualmente sólo muestran texto, sin iconos por destino**. `FaroV5WorkspaceGroup` presenta filas como Text clicable y Desarchivar separado; no se observa en esa UI un menú contextual para renombrar/fijar/archivar/borrar.
- `FaroV5ActiveChatTimeline.kt`: `Buscar en esta conversación` aparece como campo permanente encima de los mensajes al estar el timeline Ready; es una búsqueda **dentro del chat** distinta de la lupa global.
- `FaroV5TextComposer.kt`: un `OutlinedTextField` de hasta cinco líneas, botón `Enviar`, botón `Guardar borrador` cuando se ofrece y estado `Cambios sin guardar`. El guardado es explícito en ProductFirst, **no autosave**.
- `FaroV5ActiveChatScreen.kt`: inserta `FaroV5RadarPanel(inChat=true)`, el monitor sintético de recetas y la entrada sintética de gasto cuando están ofrecidos, además de Review y un botón separado `Consultar FARO` condicionado al puerto de IA. Esto favorece una composición de controles sobre el foco en la conversación.
- `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFirstDevActivity.kt`: instala `assistantRequestMode=EXPLICIT_CONSULT` y no aporta `assistantTurnPort` en la llamada al host ProductFirst; **la respuesta IA libre no queda demostrada en este host**, sin inferir fallos del motor S3 en otros hosts.
- `FaroV5SurfaceHost.kt`: inserta controles de DEV e incluye placeholder `Asunto demo seleccionado · sólo lectura`; lo validado como prueba no debe presentarse como diseño final.

No se inspeccionó una captura renderizada de ProductFirst en G15: **el diagnóstico es estructural/de código, no auditoría pixel ni TalkBack hablado**. Los ZIP P0 A–E certificados no aportan capturas de pantalla finales. No fabricar equivalencia visual.

## 3. Propuesta UX-01A — Chat cotidiano limpio (PENDIENTE DE APROBACIÓN)

### Chat sin conversaciones
- Barra superior `[Menú] FARO [Buscar]`.
- Centro: título humano `¿En qué te ayudo?` y explicación breve de modo local. Una sola acción contextual `Empezar una conversación` **sólo** después de confirmar Workspace Ready; ningún chat falso mientras Loading/Failed/Unbound.
- No crear automáticamente chats repetidos por onResume, navegación o doble gesto; conservar D08 ya certificado en su alcance.

### Chat con conversación
- Barra superior: menú, nombre de conversación o `FARO` con contexto, y búsqueda global única. El título final exacto requiere consenso humano.
- Timeline ocupa la pantalla; mensajes del usuario y de FARO diferenciados, eventos técnicos como estado discreto **sin mostrar identificadores, hashes o controles de fixtures**.
- La búsqueda *dentro de la conversación* es una acción contextual que revela temporalmente el buscador local; no un campo permanente entre cabecera y mensajes. No quitar el buscador funcional.
- Compositor anclado abajo sobre IME: entrada `Preguntale a FARO`, envío principal accesible y adjuntar sólo si la función está disponible/permitida. Estado de guardado discreto, visible cuando importa. Sin falsas respuestas ni auto-Apply.
- Radar y operaciones se presentan como **resultados o acciones contextuales** al pedido de la persona, nunca como controles DEV permanentes. Preservar sus pruebas y permisos específicos.
- Candidatos sensibles: tarjeta de propuesta legible → botón `Revisar` → confirmación humana → ejecución explícita → recibo/recuperación; cada estado verificable, sin aceptar por montar una vista.

### Sin IA configurada / con IA autorizada
- Sin IA: explicar disponibilidad local y conservar creación, consulta y operaciones manuales que existan; un mensaje almacenado no se representa como respuesta de FARO.
- Con IA: la experiencia de consulta automática vs botón explícito, consentimiento de egreso y política de modelos **quedan como decisión pendiente R3**. No activar IA, credenciales o red por cambiar la interfaz.
- Borradores: se propone evaluar guardado automático controlado, pero **NO se da por autorizado ni implementado**; primero demostrar que no duplica escritura, que el borrador permanece por conversación y que no se pierde al cambiar de chat/rotar/matar el proceso.

## 4. Propuesta UX-01B — Drawer (PENDIENTE DE APROBACIÓN)

```text
FARO                                    Buscar
─────────────────────────────────────────────
Inicio
Finanzas
Objetivos
Asuntos
SmartCompra
─────────────────────────────────────────────
Herramientas ▾
  Guardados · Actividad · Avisos       (si abierto)
─────────────────────────────────────────────
Fijados
  Conversación fijada
Recientes
  Última conversación
  ... hasta 7 no fijadas
  Ver todos...
─────────────────────────────────────────────
Nuevo chat
Ajustes
```

Ajustes y Nuevo chat permanecen en el pie. Añadir iconos semánticos a las cinco raíces, sin otro árbol de navegación ni barra inferior. Conversación seleccionada versus sección activa tienen foco único. Las acciones renombrar/fijar/desfijar/archivar/borrar confirmado deben estar en menú contextual por conversación y requieren owner/permiso exactos si faltan; **no son simples retoques visuales**. No introducirlas sin fase de integración aprobada. Herramientas conserva estado y semántica de expandido/contraído.

## 5. Hipótesis y decisiones humanas que FALTAN (no elevar por silencio)
1. ¿Barra superior en una conversación muestra `FARO` o título real del Chat?
2. ¿Guardar borrador automáticamente con el owner o mantener guardado manual? Resolver tras pruebas R3; en ningún caso perder texto sin aviso.
3. ¿El envío a una IA configurada debe disparar respuesta automáticamente bajo consentimiento vigente o exigir `Consultar FARO` separado? Sin consentimiento, nunca transmitir.
4. ¿Visibilidad de Radar/operaciones en Chat: solo tarjetas surgidas del diálogo, acciones contextuales del mensaje, o área de herramientas plegada? No colocar todos los comandos simultáneamente.

## 6. Plan de implementación (sólo propuesta, sin READY)
- **UX01-R1 · presentación**: iconos/filas, cabecera, búsqueda contextual, densidad del Chat/compositor; probar 200%/IMEs/tema claro/oscuro, foco, TalkBack semántica y no regressiones de drawer.
- **UX01-R2 · contextualidad**: navegación y controles sintéticos fuera del flujo permanente, integraciones Radar/gasto/review con identidad, grants y destinos exactos; pruebas UI nuevas focalizadas, mantener P0 histórico.
- **UX01-R3 · comportamiento sensible**: persistencia/auto-guardado opcional, presentación de UNKNOWN/receipt e IA con consentimiento; B1–B7 completos, gates y recorridos originales. No mezclar con R1 para ganar velocidad artificial.
- **G6 real**: usar G15 y TalkBack solamente con permiso humano nuevo y una candidata técnicamente lista; sin instalar ahora.

## 7. Criterios futuros de aceptación UX-01
1. Chat normal se abre sin botones técnicos ni doble navegación; primer uso fail-closed.
2. Menú y cabecera sin dos accesos globales de búsqueda ni barra inferior.
3. Chat muestra el timeline completo; buscador local solo al elegirlo.
4. Compositor usable con teclado y fuente 200% sin tapar Enviar.
5. Cambiar de conversación, regresar y reiniciar conserva selección y borradores **confirmados**, no inventa respuesta.
6. Fijados fuera del límite de siete recientes; archivados restaurables; sin foco duplicado.
7. Operación financiera nunca se aplica al enviar texto: Review, aprobación, Apply y receipt originales.
8. Error, sin IA, falta de owner, revocación o UNKNOWN no generan apariencia de éxito.
9. No nuevas lecturas de otros owners por montar Chat ni filtraciones al cambiar de foco.
10. Validar visualmente una captura/producto renderizado antes de aprobar estética; emulador != G15/TalkBack hablado.

**Decisión actual:** DISCOVERY_REVIEWED · UX01_PROPOSED_NOT_APPROVED · NO_READY · NO_CODE · NO_TESTS_RUN. Revisar con el usuario antes de autorizar a Dot la primera implementación.
