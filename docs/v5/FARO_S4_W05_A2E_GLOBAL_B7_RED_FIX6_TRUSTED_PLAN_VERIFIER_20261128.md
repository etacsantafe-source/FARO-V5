# FARO V5 — W05-A2E · B7 RED_FIX6: verificador de planes auténticos

2026-11-28. Unidad `S4_W05_A2E_GLOBAL_INVENTORY_DEV_ACCEPTANCE`.

## B7 — RED_FIX6, NO PASS

- Código `7cd89f8bf645ad633cf3ad6e54833454ffb4bfb2`, guardia `46188896201` SUCCESS, CI `46188896211` FAILURE. Artefacto original `15280722223` / ZIP SHA256 `4fce6bd3e056d4ad39b8b95978d32fc990b41caf4965b860ff297b4ca589510c`.
- XML: 82 pruebas JVM PASS de 83 esperadas incluyendo ocho de compra y ocho de recepción. Única falla en `S4W05InventoryGlobalDevAcceptanceTest.fixture:243`: `java.lang.IllegalStateException: Cannot snapshot unverified prepared review`, desde `ConversationWorkspaceStore.readBackupSnapshot:1291`, al abrir el graph de captura FBS2v9. Gradle abortó; Android API35 / APK final NOT_RUN.
- Causa confirmada: la prueba ha creado de verdad dos planes COMMITTED en Workspace SQL12. `FaroV5Household12V9StagedReplay(root,gate,{})` sin `planVerifier` abre Workspace con el verificador deny-all (seguro), por lo que se niega a exportar los planes. La solución NO es eliminar COMMITTED ni construir snapshots sintéticos: pasar `CanonicalPreparedPlanEnvelopeVerifier` explícito, ya existente, al capturador, a los replayers y al cutover DEV SQL13/14/15.
- Brecha independiente localizada por auditoría de código (no observada todavía en CI): `FaroV5Household15PreCutoverReadback` tiene `mapper` y `semantic` sin `planVerifier` inyectable y `FaroV5Household15Evidence2DevJournaledCutover.verifyOnly` instancia ese lector sin reenviar el `planVerifier` que **ya posee** el cutover. Cuando haya planes reales COMMITTED, fallaría igual en la verificación integral del precutover. Unir ese cableado tipado, sin relajar la comprobación.
- B7 = RED_FIX sobre la misma unidad. Cambio a código funcional requiere **delta B1–B5 nuevo, guardia independiente y permiso exact4**; no reusar el permiso anterior exact2 para las dos rutas nuevas. Rutas propuestas: test existente, workflow existente, `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household15PreCutoverReadback.kt` y `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household15Evidence2DevJournaledCutover.kt`.
- Preservar constructor anterior con verificador opcional **null por defecto** y comportamiento fail-closed; solo el cutover de prueba inyecta verificador canónico de planes y propaga por el mismo contexto autorizado. Test replays SQL12/13/14/15 y cutovers 13/14/15 lo pasan explícitamente.
- Repetir CI por el SHA nuevo, incluir regresiones ya definidas (83 XML casos únicos) y Android API35 200%, APK DEV. Rechazar planeaciones inválidas. A2E no CLOSED hasta B7 íntegro.
- V2 productiva, stock real, pagos, Auto/Noche y APIs pagas OFF; Moto G15 NOT_RUN.
