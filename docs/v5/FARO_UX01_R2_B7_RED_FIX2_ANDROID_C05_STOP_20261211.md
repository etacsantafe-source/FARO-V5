# FARO V5 · UX01-R2 · B7 RED_FIX2 / STOP · pruebas originales Android API35

Fecha: 2026-12-11 (Argentina). Unidad: \`S4_PRODUCT_FIRST_UX01_R2_CHAT_CONTEXTUAL_TOOLS_DEV\`.
**Veredicto: B7 RED_FIX, NO B7 PASS, STOP acotado para revisar C05 sin alterar motores ni hosts.**
Código de UX01-R2: \`b1eb205fb633f816c745165d3e4d0db61629a803\`.
RED_FIX1 Kotlin (sólo tests/workflow): \`142ccd86570ae155f880691a71b7de534ff50520\`.
La guardia de código exacto \`48775908611\` dio SUCCESS. El permiso que habilitó RED_FIX1 fue \`e75d2c921bf7a3e007fca9616706dd64e4608a37\`, guardia \`48775643227\` SUCCESS. No tocar código G15/W11/producción.

## B7 · CI original Android y XML inspeccionados

- Workflow: https://github.com/etacsantafe-source/FARO-V5/actions/runs/48775908630; **run 48775908630**, commit \`142ccd86570ae155f880691a71b7de534ff50520\`, attempt 3 **FAILURE** en pruebas instrumentadas. El build de app y androidTest APK **PASS** en intento 3. La etapa de verificación final de 8/8 se omite por fail previo, no hay certificado global.
- ZIP de evidencia original **artifact 16518879870**, https://github.com/etacsantafe-source/FARO-V5/actions/runs/48775908630/artifacts/16518879870; digest ZIP SHA-256 \`ae269d2f513296ba92a2774490db02ad0e712e81b3fc71d8e205dad96064924c\`.
- XML JUnit real del emulador API35: \`v5/app/build/outputs/androidTest-results/connected/productFirstDev/TEST-test(AVD) - 15-_app-.xml\`; SHA-256 \`f32d33c002da8efefb8097f25548e107de2ff29978c74360b33420f500d5489a\`, **8 tests, 1 failure, 0 errors, 0 skipped**.
- **PASS 7/8:** C01 Chat sin Radar vacío y compositor; C02 Radar Inicio; C03 gasto sintético y avisos nativos ofrecidos mediante fixture; C04 Review PENDING/RECOVERING_UNKNOWN visible; C06 aislamiento legado/ProductFirst; C07 tema claro/oscuro, fuente 200%, IME y capturas; C08 RecoveryRequired sin retry automático.
- **FAIL 1/8:** C05 \`c05NewConversationDoesNotReintroduceChatRadar\`, timeout \`ComposeTimeoutException\` tras 45 segundos en línea164 de \`S4UX01R2ContextualToolsAndroidTest.kt\`, esperando que \`session().workspaceReadPort.readSnapshot().activeConversationId\` difiriera del ID anterior tras pulsar "Crear una conversación nueva". No se confirmó la selección canónica nueva. Se ignora si la causa reside en una limitación del fixture, la operación del Workspace o la superficie de navegación: **no inventar diagnóstico ni tomar el FAIL como PASS**.
- **Reproducción:** intento 2 del mismo run \`48775908630\`, job \`149952505395\`, XML original de artifact \`16518687546\`, **6 PASS / 2 FAIL (C05 y C07)**. En captura \`chat-dark.png\` del intento2 se observó diálogo del sistema "Pixel Launcher isn't responding", lo cual impedía dar por probado un defecto de FARO en C07. Intento3 C07 sí pasó, con capturas auténticas.
- Intento 1 de run \`48775908630\`: FAILED por Maven Central HTTP429 (no alcanzó casos Android). RED_FIX1 original run \`48774484559\` FAIL Kotlin INTERFACE_AS_FUNCTION, documentado en \`docs/v5/FARO_UX01_R2_B7_RED_FIX1_CI_ORIGINAL_20261211.md\`, no repetir.
- Datos del intento3: \`source-sha.txt=142ccd86570ae155f880691a71b7de534ff50520\`, API35, fuente=2.0, airplane=1, wifi=0, APK SHA-256 \`d2016254c15f5bcec38b3027535f38c028d66dec6e0ff7aa76b524da92d2b879\`, ausencia de INTERNET en permisos APK. No se instaló ni modificó G15.
- Cuatro capturas **PNG originales verificadas** a 1080x2340, todas distintas, SHA-256:
  - \`ux01-r2-evidence/chat-dark.png\`: \`1c8b8cc05f03ce3a940ad48fb4fa03b3658a34a212c1755eb66e7cd06ee8bf29\`
  - \`ux01-r2-evidence/chat-light.png\`: \`085662a41a2d0a6ae97bebde80d88b495c9d0ecae2eceb9fb5afa7f46a27b678\`
  - \`ux01-r2-evidence/home-dark.png\`: \`4d41b3fe34af5d642afb69057bd077d9152cf006cd9d51a91800bd5dc38bf4f3\`
  - \`ux01-r2-evidence/home-light.png\`: \`a4bdb5b17a9e66755e49b8f4cae3c256c2450638e89563560a5696f99e1da294\`

## Diferencial y límites de autoridad

R2 modifica sólo la composición de Radar de Chat con \`LocalFaroV5ProductVisual.current\` bajo ProductFirst DEV. No se tocó \`FaroV5RadarPanels.kt\`, \`FaroV5SurfaceHost.kt\`, \`FaroV5ShellNavigation.kt\`, los owners, Apply, SQL16, IA, permisos ni el gasto. El test C05 requiere determinar por qué la nueva selección canónica no cambió. Alterar el host de navegación o el owner requeriría ruta adicional no autorizada; **STOP**, no ampliar alcance ni ocultar el fallo haciendo un mock que reemplace el efecto real.
No repetir P0 A–E 21/21 ni UX01-R1 8/8+1 previos. No marcar IA libre, recibos de Cocina en Chat, Radar con fuentes en Chat ni aceptación física como verificados.

## Checkpoint y siguiente paso

Cerrar permiso en BLOCKED con \`last_code_review\` de \`142ccd...\` marcado RED_FIX y evidencia de este documento \`## B7\`. Dejar writer remoto RELEASED tras checkpoint; verificar guardia documental del SHA publicado. El siguiente turno debe realizar **diagnóstico READ_ONLY dirigido a C05** en la selección real del nuevo Chat (log exacto del owner/Workspace, snackbar, identidad y flujo del drawer) y decidir si puede corregirse en los tres literales originales o si requiere autorización humana para una cuarta ruta. No emitir READY, B6 ni B7 PASS hasta aclarar la causa; no ejecutar Auto/Noche, G15/W11 ni producción.
