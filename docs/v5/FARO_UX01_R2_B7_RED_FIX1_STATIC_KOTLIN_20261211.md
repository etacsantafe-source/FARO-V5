# FARO V5 · UX01-R2 · RED_FIX1 estático Kotlin y preparación diferencial B1–B5

Fecha Argentina 2026-12-11. Unidad S4_PRODUCT_FIRST_UX01_R2_CHAT_CONTEXTUAL_TOOLS_DEV.
Código B6 auditado: b1eb205fb633f816c745165d3e4d0db61629a803. Guardia funcional 48774484376 SUCCESS confirmó protocolo y READY padre b984e1203cf1f9aac727d286369437a2ddd8d2c4.
Estado: B7 RED_FIX. CI inicial Android API35 48774484559 EN EJECUCIÓN al detectar incompatibilidad; NO afirmar que falló en CI ni C01–C08 PASS. Evidencia independiente: interfaz real y compilador Kotlin aislado. G15 NOT_RUN.

## B1 · Evidencia V5 actual y defecto
La UI cambia solo el montaje de FaroV5RadarPanel(inChat=true) bajo !LocalFaroV5ProductVisual.current. No toca Review, gasto, recetas ni owners. Tres rutas publicadas dentro de READY.
Los casos c04 y c08 del nuevo S4UX01R2ContextualToolsAndroidTest.kt instancian ConversationApplyRequestPort mediante una lambda. La declaración real en v5/kernel/contracts/src/main/kotlin/ar/com/faro/v5/kernel/contracts/ConversationApplyRequestPort.kt es interface ConversationApplyRequestPort con suspend fun request(...), NO fun interface. Kotlin no admite construcción SAM de interfaces Kotlin normales. Reproducción local: declarar una interfaz ordinaria de un método suspend y escribir val broken = R2Port { "test" } produce error: interface R2Port does not have constructors.
Hallazgo de compilación, no de autoridad o datos. El run original es fuente de verdad para su conclusión.

## B2 · Delta exacto de corrección
- Sustituir las dos instancias lambda ConversationApplyRequestPort por object : ConversationApplyRequestPort con override suspend fun request(context: ConversationPlanReviewContext). El resultado sigue sintético y nunca se ejecuta Apply real.
- En CI focalizada, verificar que los paths realmente cambiados son un subconjunto no vacío de los literales READY, en vez de exigir cambios en los tres archivos. Mantener preflight, FARO-UNIT, XML originales y PNG API35.
- No reabrir P0/R1, ni alterar interfaz, fuentes, owners, SQL16 o egress.

## B3 · Alternativas
Convertir ConversationApplyRequestPort a fun interface tocaría el contrato fuera de alcance. El objeto explícito en la ruta de test resuelve el tipo; la CI acepta solo subconjuntos autorizados, nunca rutas adicionales.

## B4 · Rutas literales del RED_FIX1
1. v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4UX01R2ContextualToolsAndroidTest.kt
2. .github/workflows/faro-v5-product-first-ux01-r2-contextual-tools-android.yml

Subconjunto de las tres rutas que el usuario aprobó expresamente. No existe nuevo READY en esta ficha; requiere guardia documental SUCCESS y READY separado. FaroV5ActiveChatScreen.kt ya está implementado y NO se modifica en este RED_FIX.

## B5 · Adversarial y aceptación
- Los mocks c04/c08 solo presentan Review pendiente, UNKNOWN y RecoveryRequired; sin mutaciones Workspace ni Apply.
- Compilar Kotlin y correr Android API35 C01–C08, fuente 200 %, IME, tema oscuro/claro, Radar Inicio intacto, gasto/avisos visibles, sin Internet, cuatro PNG y XML originales.
- Workflow: cada archivo cambiado debe estar en conjunto READY, sin ampliar rutas; ejecutar faro-protocol-gate.py preflight. Ante nuevos defectos, registrar RED_FIX sucesivos de misma unidad, sin fingir PASS.
- G15, W11, P0, IA, transacciones reales, producción y Auto/Noche intactos.

## B7 · Auditoría negativa del primer B6, NO cierre funcional
RED_FIX demostrado por incompatibilidad de tipos Kotlin en código b1eb205fb633f816c745165d3e4d0db61629a803. Guardia SUCCESS no equivale a compilar tests. CI original 48774484559 pendiente al publicar esta auditoría; su conclusión real se preservará. Sin Android originales NO hay B7 PASS ni promoción. READY de RED_FIX1 requiere guardia documental SUCCESS y commit de permiso separado.
