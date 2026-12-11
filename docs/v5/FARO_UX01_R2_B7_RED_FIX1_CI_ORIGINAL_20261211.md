# FARO V5 · UX01-R2 · B7 RED_FIX1 confirmado por CI original

Fecha: 2026-12-11. Unidad S4_PRODUCT_FIRST_UX01_R2_CHAT_CONTEXTUAL_TOOLS_DEV. Código auditado: b1eb205fb633f816c745165d3e4d0db61629a803.

## B7 · Resultado original y causa
- Guardia funcional 48774484376 SUCCESS sobre el SHA correcto. Es verificación de protocolo, no certificación Android.
- Run original Android API35 48774484559 FINAL: FAILURE, job 149946708839, build Gradle termina con Kotlin INTERFACE_AS_FUNCTION y código 1, artefacto parcial 16517409748 (no incluye XML de casos ni capturas).
- Error literal de compilación: Interface 'interface ConversationApplyRequestPort : Any' does not have constructors. Localización: S4UX01R2ContextualToolsAndroidTest.kt, línea 142 (c04); otro uso análogo c08 debe corregirse para evitar el mismo fallo. El tipo contractual es interface y NO fun interface.
- Tests C01–C08: NOT_RUN, 0/8. No APK de prueba aceptada ni XML/screenshot originales. No extender PASS R1/P0 al delta.
- Documento de auditoría diferencial previo: docs/v5/FARO_UX01_R2_B7_RED_FIX1_STATIC_KOTLIN_20261211.md (contiene B1–B5 y B7 RED_FIX). La anotación allí de CI pendiente fue fiel a su hora de publicación.
- Guardia del commit de documentos 48775066021 FAILURE únicamente en preflight del permiso obsoleto READY después de B6: STOP previous code change has no B7 disposition. El audit_range sí fue SUCCESS. Se corrige cerrando permiso a BLOCKED y registrando B7 RED_FIX antes del nuevo READY.

## Decisión
RED_FIX, no PASS. Paquete restante solo test Kotlin y workflow exactos de B4 del documento diferencial. En siguiente commit documental cerrar permiso BLOCKED, verificar guardia SUCCESS, y solo entonces emitir nuevo READY exacto de dos rutas. Sin código bajo BLOCKED; no cambio de motores, permisos reales, G15, W11, P0 ni Auto/Noche.
