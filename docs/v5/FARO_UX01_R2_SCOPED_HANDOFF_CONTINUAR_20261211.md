# FARO V5 · Relevo al chat nuevo · UX01-R2 acotado

**Fecha:** 2026-12-11 (Argentina). **Unidad:** `UX01_R2_SCOPED_CONTINUITY_HANDOFF_DOC_ONLY`. **Estado de este documento:** handoff documental; **NO READY / NO B6 / NO B7 para R2**. Su publicación no concede permiso de código.

## Para «Continuar FARO V5» en un chat nuevo
1. Consultar GitHub **en vivo**: repositorio `etacsantafe-source/FARO-V5`, rama `work/s3-night-20261102`, HEAD, `AGENTS.md`, `docs/v5/FARO_CONTINUITY_POINTER.json`, `docs/v5/FARO_PROTOCOL_WORK_PERMIT.json`, guardia del HEAD y **writer global CAS remoto** `faro-v5-writer-lock`. No asumir que los SHA y la época de abajo siguen vigentes si Dot avanzó. No pisar a otro writer.
2. Leer este relevo y `docs/v5/FARO_UX01_R2_CONTEXTUAL_CHAT_TOOLS_B1_B5_NO_READY_20261211.md`. Este último es el **contrato R2 original demasiado amplio** y debe **corregirse antes de READY**. Reusar las auditorías y evidencia ya obtenidas, no rehacer P0 A–E ni UX01-R1.
3. Respetar la decisión humana: **opción 1, R2 acotado a lo disponible**. Dot diagnosticó el límite y preparó esta corrección sin publicarla. Se autorizó la orientación del diseño, **NO código ni READY**. No confundir el visto bueno al enfoque con una autorización literal de rutas.
4. Preparar y publicar contrato R2 corregido con B1–B5 proporcional, guardia SUCCESS y writer RELEASED. Para B6 se necesita consentimiento humano **específico** para el paquete exacto, READY documental separado y preflight PASS, antes de cualquier código. Si Dot está trabajando, esperar a que entregue; no competir por writer. Continuar después con revisión independiente usuario+asistente y pruebas.
5. Asegurar entrega útil: Chat realmente menos cargado, XML y capturas auténticas de ProductFirst DEV claro/oscuro al 200%, comprobación de IME, cambio de Chat y avisos. No marcar casos fuera del alcance como PASS.
6. No tocar G15, W11, motores P0, SQL16, Apply, owners, permisos, IA, egress, producción ni Auto/Noche; no APIs pagas. «La IA piensa, FARO ejecuta».

## Avances cerrados, sin repetir
- **P0 A–E auditados independientemente y PASS DEV**, total **21/21** en sus suites originales, no equivalentes a aceptación productiva ni campaña física G15. Checkpoint de cierre DEV `06e71d740623196239f458fdc7b7592926d6bca7`.
- **UX01-R1 visual ProductFirst DEV B7 PASS**: código `927f1cc7265857d0d4d4dfb168139f7cc8f8650d`, CI Android API35 `48698654786` intento 3 **8/8 casos visuales + 1/1 recuperación fría de borrador**, cuatro PNG reales y XML originales, ZIP `16480744926`, hash SHA-256 `efbaff688d7668cc3ebe2fbdb73f06f91a652e32ba91f9c9dbdc57f0edfc9295`; guardia final `48700723862` SUCCESS; checkpoint R1 `df9aa94193aa97003aa9f3104a41c892acaf78c0`. Permiso R1 consumido/BLOCKED, G15/TalkBack hablado NOT_RUN.
- **Simulación visual general aprobada** por usuario: FARO oscuro sobrio, moderno, iconos representativos, acentos violetas discretos, pocos controles y superficies coherentes. Chat-first, drawer sin fila Chat duplicada ni barra inferior. La simulación no prueba IA operativa ni datos reales.
- **R2 original solo preauditoría**: `docs/v5/FARO_UX01_R2_CONTEXTUAL_CHAT_TOOLS_B1_B5_NO_READY_20261211.md`; checkpoint anterior `db5e86b7e85eef1d4ce29a477c9c3f104ceeb26b`, guardia `48715233632` SUCCESS, writer previo RELEASED época 4032, permiso BLOCKED sin rutas. Dot no publicó READY, B6 ni CI nueva.

## Actualización documental posterior al handoff — B1–B5 corregidos

Ficha B1–B5 de R2 acotado: [`docs/v5/FARO_UX01_R2_SCOPED_CHAT_B1_B5_NO_READY_20261211.md`](FARO_UX01_R2_SCOPED_CHAT_B1_B5_NO_READY_20261211.md). Se reemplaza la propuesta original de acordeón por un único ajuste de montaje de Radar en ProductFirst DEV; no ocultar gasto/avisos y no prometer recibo Cocina. **La ficha nueva NO concede READY ni autoriza código**. El orden siguiente es verificar guardia documental, solicitar autorización literal del alcance corregido y después emitir READY por separado.

## Diagnóstico técnico de Dot y decisión de acotar
Dot informó: en ProductFirst DEV, la lectura Radar autorizada está en **Inicio**, no en Chat; el launcher **no ofrece recibos sintéticos de Cocina en Chat**; plegar el bloque de gastos tal como se propuso ocultaría sus **avisos nativos** aun con una Review pendiente. Por eso los casos del R2 original sobre Radar con datos en Chat, recibo de Cocina y plegado de gasto no se pueden certificar fielmente en tres rutas.

**Nuevo contrato de comportamiento R2 acotado, orientación humana seleccionada:**
- En Chat ProductFirst con conversación activa **no mostrar «Radar / Sin fuentes habilitadas» de forma permanente**. La consulta Radar ofrecida con autoridad en **Inicio** permanece allí; **no fingir fuente de Chat ni éxito**.
- No agregar acción para recibo sintético de Cocina que el launcher no ofrece. No representar esa ausencia como función certificada.
- Mantener **entrada de gasto sintético y todos sus avisos nativos visibles en su presentación actual**. No plegarlos ni esconder mensajes/errores/revisiones pendientes.
- **Review canónica, alertas y estados de resultado incierto** siempre visibles y fuera de plegables. Sin mutar Apply, permisos, lectura de datos, selección, idempotencia o flujo de IA.
- Mantener un opt-in visual **sólo ProductFirst**; otros hosts DEV siguen con comportamiento previo.
- Resultado visible esperado: Chat menos técnico y seguro, sin sacrificar capacidades reales. **R2-B integración completa se pospone** para un paquete independiente, con permisos/owners, puertos, evidencia y autorización nuevos.

**Tres rutas candidatas conservadas, NO AUTORIZADAS aún:**
1. `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ActiveChatScreen.kt` — desacoplar la presentación permanente de Radar en ProductFirst; preservar gasto/avisos, Review y estados.
2. `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4UX01R2ContextualToolsAndroidTest.kt` — pruebas de capacidades reales.
3. `.github/workflows/faro-v5-product-first-ux01-r2-contextual-tools-android.yml` — CI Android API35 con pruebas y capturas originales.

**Pruebas objetivo acotadas (no ejecutadas):** Chat oscuro/claro, fuente 200%, teclado y Enviar, ausencia de Radar sin fuentes en Chat, conservación de Radar Inicio, cambio de conversación, entrada/avisos de gasto visibles, Review/error/UNKNOWN sin esconder, otros hosts intactos. Los escenarios de Radar con datos autorizado en Chat y recibos Cocina en Chat quedan expresamente **OUT_OF_SCOPE / NOT_RUN**, nunca PASS. Evaluar fixture para Review pendiente: si no se puede montar en estas rutas, registrar límite y no inventar resultado.

## Responsabilidades y secuencia
- Dot hace el cierre de su preparación actual; **usuario+asistente retoman la auditoría y deciden si implementar nosotros** o pedir a Dot, evitando duplicar trabajo. En el momento del relevo no hay permiso funcional R2 ni trabajo B6 que deba continuarse silenciosamente.
- Próximo trabajo recomendado: contrato reajustado y guardia documental; luego autorización literal R2, READY, B6, Android API35 focalizada, B7 y comparación de capturas con la simulación aprobada. Tras R2, avanzar UX02 Inicio, UX03 Finanzas y aceptación real G15 solo con autorización expresa.
- Termómetro de esta conversación: **🟠 ALTO → mudanza voluntaria**. En el chat nuevo reiniciar el termómetro cualitativo 🟢/🟡/🟠/🔴 según extensión, sin inferir porcentaje exacto de tokens.

## Estado de entrada al cierre documental
Base GitHub verificada **antes de publicar este handoff**: HEAD `db5e86b7e85eef1d4ce29a477c9c3f104ceeb26b`, guardia `48715233632` SUCCESS, permiso BLOCKED (0 rutas), writer remoto RELEASED época 4032. **El SHA final del handoff, la guardia y época final del writer deben releerse** después del commit, nunca inferirse por este texto.

## Frase de reanudación
**`Continuar FARO V5`**. No es permiso para código nuevo. Recuperar este relevo desde `last_handoff` del puntero, verificar HEAD/guardia/permit/writer y seguir con R2 acotado sin repetir certificaciones.
