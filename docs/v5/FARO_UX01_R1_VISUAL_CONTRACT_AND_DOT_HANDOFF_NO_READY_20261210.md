# FARO V5 · UX01-R1 · Contrato visual Chat + drawer y handoff técnico acotado

Fecha 2026-12-10 (Argentina). Estado: **DISEÑO DIRECCIONAL APROBADO / PAQUETE R1 PREPARADO / NO_READY / B6 NOT_RUN**. Este documento aplica **prospectivamente** a FARO V5, no a V4.4. Referencia: checkpoint documental de aprobación visual `d3e2e9754138f67188ac59b778b125c709708280` y `docs/v5/FARO_UX01_CHAT_DRAWER_DESIGN_DRAFT_NO_READY_20261210.md`. No declara pantalla real validada, no aporta fotografías de ProductFirst en dispositivo y no sustituye aceptación humana del APK.

## Autoridad y alcance
El usuario **aprobó la estética general** de la simulación integral de FARO V5 en la conversación: tema oscuro sobrio, tarjetas compactas, acento violeta moderado, tipografía clara, iconos reconocibles con etiquetas, navegación fluida y Chat como centro de la experiencia. El mockup es conceptual, no un diseño pixel-perfect ni prueba de datos. Se conservan P00-D02–D08 y P06-U01–U07. En particular:
- El mockup ilustró una fila Chat en el drawer, **pero la norma V5 la excluye**: Chat se abre al entrar y se recupera mediante conversación/acción contextual, sin fila redundante, ni barra inferior.
- Los números, saludos, IA y estados de colores de la simulación son **ficticios**. Nunca fabricar un resultado del owner o mensaje de IA.
- El gráfico compacto de Finanzas sigue teniendo **M-6 a M+5, línea cero visible, negativos en rojo bajo cero y monedas separadas**, aunque el mockup simplificado no lo muestre.
- Cocina permanece dentro de SmartCompra, y Radar se presenta en Inicio, Chat y Asuntos, nunca como raíz de navegación.

**Objetivo R1**: que ProductFirst DEV presente un Chat y drawer estéticamente coherentes, sin modificar Workspace/owners, selección, permisos, Apply, recibos ni flujo real de IA. La contextualidad del Radar y controles sintéticos es UX01-R2, no R1; operaciones, autoguardado/IA son UX01-R3 y necesitan autorización separada.

## B1 — Estado real de V5 y evidencia reutilizada
Fuente actual: `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/`. El shell `FaroV5ShellNavigation.kt` ya abre Chat, coloca lupa global arriba, contiene cinco raíces, Herramientas plegable, fijados, recientes, archivados, Nuevo chat y Ajustes. Las cinco `NavigationDrawerItem` primarias no tienen iconos, solo texto. `FaroV5ActiveChatTimeline.kt` muestra siempre la búsqueda local cuando el timeline está Ready. `FaroV5TextComposer.kt` tiene campo hasta cinco líneas, `Guardar borrador` explícito y `Enviar`. `FaroV5MessageTimeline.kt` ya diferencia emisor mediante colores y alineación. `FaroV5Theme.kt` ofrece dark/light y actualmente usa primario dorado y azules oscuros. `FaroV5SurfaceHost.kt` aplica theme común. `FaroV5ActiveChatScreen.kt` controla semántica y acciones de mensajes; **no modificarlo en R1 salvo nueva autorización exacta**.

Evidencias ya aprovechables, sin repetirlas: ProductFirst G0/Chat primer uso, P001B cold start y drawer (CI 48206196989 y 48280432687); P0 A–E auditoría independiente DEV, último checkpoint `06e71d740623196239f458fdc7b7592926d6bca7`, guardia 48672880428 SUCCESS. Los PASS existentes no equivalen a captura del nuevo diseño. G15 y TalkBack hablado: NOT_RUN aquí.

## B2 — Delta contra V5 vigente
1. **Tema**: ProductFirst incorpora una **variante visual opt-in** negra/gris carbón con acento violeta discreto. No cambiar de modo silencioso los tokens globales de las otras variantes W11/DEV; mantener alternativa clara legible y respetar preferencia de accesibilidad. Los colores finales se ajustan por contraste, no por RGB hipotético de una imagen.
2. **Cabecera Chat**: `[menú] FARO [buscar]`, una única lupa global; título de sección normal cuando no es Chat. No iconos adicionales permanentes.
3. **Drawer**: cinco raíces con iconos semánticos y rótulo (Inicio=casa; Finanzas=billetera; Objetivos=meta; Asuntos=lista; SmartCompra=carrito); divisores discretos; Herramientas desplegable, con Guardados/Actividad/Avisos sangrados cuando expandido; Fijados separado de siete Recientes no fijados, Ver todos y archivados; Nuevo chat y Ajustes en pie. **Sin fila Chat**.
4. **Timeline**: texto y burbujas diferenciados, espacio natural, estados discretos sin ocultar errores reales; la caja `Buscar en esta conversación` está **cerrada por defecto** y aparece por una acción local contextual accesible (no es otra búsqueda global). Debe conservar término/resultados mientras esté abierta, permitir cerrar/limpiar y no robar foco del compositor.
5. **Compositor**: entrada inferior limpia `Preguntale a FARO` y enviar claro; adjuntar solo si existe su puerto/permiso. Guardar borrador explícito sigue accesible desde acción contextual sin afirmar autoguardado ni ocultar `Cambios sin guardar` cuando importa. No convertir `Enviar` en `Consultar IA` si ProductFirst no tiene puerto de IA.
6. **Vacío/errores**: primer inicio simple, una acción `Empezar una conversación` sólo con Workspace READY; `Loading/Failed/Unbound` se representan fielmente. Nada de respuestas ficticias o montos mock como Reality.

## B3 — Alternativa elegida
**Elegida**: reutilizar Compose Material3 y contratos V5, agregar variante visual opt-in para ProductFirst desde el host mediante control `s4NavigationMode` o equivalente existente, sin nuevo owner. Iconos Material ya disponibles, nunca importar dependencias ni copiar V4.4. **Descartadas**: cambiar el tema global sin aislar W11, agregar raíz Chat, barra inferior, nuevas APIs/IA o trasladar datos ficticios del collage al producto. Si el aislamiento exige otros archivos que los de B4, **STOP; no extender el permiso unilateralmente**.

## B4 — Dos pantallas objetivo, comportamiento y paquete exacto CANDIDATO (NO READY)

### Pantalla Chat en ProductFirst
```text
≡  FARO                                             Buscar
──────────────────────────────────────────────────────────
[mensaje usuario alineado a derecha, violeta tenue]
FARO
[respuesta confirmada y legible, sin simular IA]
    [tarjeta contextual si la función real está disponible]
                           (timeline predominante)
──────────────────────────────────────────────────────────
[adjuntar si corresponde] [Preguntale a FARO…] [Enviar]
(borrador/alerta de envío sólo si el estado real lo requiere)
```
La ilustración no autoriza respuesta remota ni lectura financiera. Si aún no existe IA, mostrar mensajes guardados y su estado real. Si hay una propuesta de Apply, **R1 no altera** el flujo seguro previo.

### Drawer ProductFirst
```text
FARO                                                 Buscar
──────────────────────────────────────────────────────────
⌂ Inicio                   [seleccionado si es destino actual]
▣ Finanzas
◎ Objetivos
☷ Asuntos
🛒 SmartCompra
──────────────────────────────────────────────────────────
▢ Herramientas ▾
   Guardados
   Actividad
   Avisos
──────────────────────────────────────────────────────────
Fijados
  ... (fuera del cupo)
Recientes
  ... máximo 7 no fijados
  Ver todos / Ocultar anteriores
──────────────────────────────────────────────────────────
+ Nuevo chat
⚙ Ajustes
```
Iconos ilustrativos: Compose Material icons semánticos, no glifos emoji obligatorios. Conserva estado, scroll, pie y accesibilidad. Busca/Chat no duplicados.

### Ocho rutas literales candidatas para una unidad ProductFirst R1
1. `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5Theme.kt` — estilo opcional, sin romper dark/light global.
2. `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5SurfaceHost.kt` — selección de variante ProductFirst aislada, sin cambiar owner.
3. `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ShellNavigation.kt` — cabecera, iconos, jerarquía drawer, primer uso.
4. `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ActiveChatTimeline.kt` — búsqueda local contextual y timeline libre.
5. `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5MessageTimeline.kt` — burbujas/espacio/estado.
6. `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5TextComposer.kt` — compositor, visibilidad contextual del guardado existente.
7. `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4UX01R1VisualAndroidTest.kt` — casos focalizados nuevos.
8. `.github/workflows/faro-v5-product-first-ux01-r1-visual-android.yml` — CI nueva, Android API35 y ZIP original.

Este listado **no es permiso**. Antes de B6: verificación remote writer CAS y HEAD; documento B1–B5 según protocolo adaptativo, evidencia de blobs y guardia SUCCESS; el humano autoriza **estas rutas exactas**, READY separado, preflight, B6 `FARO-UNIT`, XML original y B7. Si R1 necesita editar `FaroV5ActiveChatScreen.kt` o propietarios, detenerse y documentar el cambio de alcance.

## B5 — Riesgo, pruebas diferenciales, criterios de salida
**R1 visual con superficie compartida**, tratar cualquier integración nueva como R2 si toca host/navegación; jamás rebajar un cambio de ACL, Apply o persistencia a R1. Las pruebas **no están ejecutadas todavía**.

| ID | Prueba Android focalizada | Aceptación |
| --- | --- | --- |
| V01 | ProductFirst en oscuro y claro, cuenta/owner indisponible | Sin colores ilegibles, sin filtro falso y sin efecto sobre W11 |
| V02 | Primera apertura READY vs Loading/Failed/Unbound | Solo una acción contextual y sin conversación ficticia |
| V03 | Drawer estrecho, 200%, rotación y pie | 5 raíces, iconos etiquetados, Herramientas expandible, sin Chat raíz/Barra inferior |
| V04 | Buscar global y buscar en Chat | Una sola búsqueda global; búsqueda local cerrada por defecto, abre/cierra y no altera Chat |
| V05 | Chat con mensajes, IME y fuente 200% | Timeline predominante, Enviar no tapado, scroll, contraste y estado legible |
| V06 | Borrador editado, sin guardar, guardado y luego reinicio | Estado verdadero, guardado manual accesible, sin autosave fingido ni pérdida de borrador confirmado |
| V07 | Alternar Chat, Inicio y un reciente | Un solo foco/selección canónica; sin duplicados al regresar |
| V08 | Chat con puertos ausentes y revisión pendiente | No fabricar respuesta/receipt, no disparar Apply ni leer Radar por montar UI |

Guardar screenshot **real** de ProductFirst DEV, estado Chat/drawer, 360dp y fuente 200%, tema oscuro y claro, y XML original asociada al SHA probado. No llamar a la simulación imagen de la app real. Verificar TalkBack semántica; **TalkBack hablado en G15 permanece NOT_RUN**. Mantener suites P0 certificadas sin reejecutar salvo regresión afectada. Si falla algún caso: RED_FIX, nunca PASS por apariencia.

## Separación posterior
- **UX01-R2**: Radar y operaciones contextuales, sin botones de prueba permanentes; requerirá estudiar `FaroV5ActiveChatScreen.kt`, ProductoFirst, identidad y grants propios.
- **UX01-R3**: autosave opcional, IA por consentimiento, estados UNKNOWN y recibos: evaluación sensible R3, controles completos y autorización independiente.
- **UX02/UX03**: Inicio/Finanzas con el mismo lenguaje visual; 12 meses y colores financieros aprobados.
- **G6**: aceptación física Moto G15 y TalkBack hablado tras candidata estable y autorización humana.

## Checkpoint de preparación
**`UX01_R1_SPEC_PREPARED_NO_READY`**. Trabajo documental, no código, sin nuevos PASS de Android/JVM, no hay nuevas rutas autorizadas. El cierre exige HEAD remoto al SHA documental, guardia seven-block-evidence SUCCESS y writer CAS RELEASED; sin esos tres, reportar BLOQUEADO.
