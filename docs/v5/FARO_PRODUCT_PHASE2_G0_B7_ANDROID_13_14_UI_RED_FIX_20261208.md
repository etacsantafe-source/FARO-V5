# FARO V5 · Product First G0 · B7 RED_FIX de aceptación Android (13/14)

Fecha 2026-12-08. Unidad: `S4_PRODUCT_FIRST_F2_G0_ISOLATED_CHAT_HOST_DEV`.
**Código auditado** `6cf9aa81dbe3b91e5afe02c5134af9ec16e11260`. **B7: RED_FIX DEL MISMO ALCANCE**; no declarar G0 PASS aún.

## B1 — Evidencia original y resultado exacto

Guardia de protocolo `48114538418` SUCCESS. CI G0 `48114539014`: intento 1 FAILURE por HTTP 429 Maven Central de dependencia externa, sin evidencia funcional; reejecución exclusiva del mismo job, intento 2 (job `147649966097`), compilación **PASS**, manifiesto+firma de app/test **PASS**, emulador Android API35 completó **14/14 ejecutados, 13 PASS, 1 FAIL**.
Caso fallido: `S4G0ProductFirstHostAndroidTest.g0T04ConversationPersistsAfterHostRecreation` — `ComposeTimeoutException` tras 60 segundos, en línea **73**; esperaba al menos dos entradas con `hasSetTextAction()` cuando el Workspace local está vacío. No hay evidencia de defecto de persistencia: no llegó a escribir ni recrear el Activity.
Original XML y metadatos empaquetados por GitHub Actions en artefacto `16194400444`, `faro-product-first-g0-original-android-xml-and-manifest`, 4685 bytes: https://github.com/etacsantafe-source/FARO-V5/actions/runs/48114539014/artifacts/16194400444 . El log CI señala explícitamente 13/14 y el stack de la línea 73. No inferir el estado de otros 14 casos a partir de simple compile; son pruebas originales de la reejecución.

## B2 — Comparación funcional con código canónico

La pantalla `FaroV5ShellNavigation.kt` ya exige selección de conversación real y tiene botón `Crear una conversación nueva` en drawer, habilitado una vez verificado Workspace (`selectChat(newChat=true)`, confirmación `ConversationSelectionResult.Saved`). Un dispositivo recién inicializado **no tiene conversación activa**, por lo que la prueba no puede suponer dos editores preexistentes como en W10, donde el caso histórico tenía setup sintético con chat. La app no debe crear conversaciones de oficio para satisfacer el test.

## B3 — Alternativas revisadas

- Auto-crear Chat desde Activity al iniciar: DESCARTADA. Provoca escritura implícita y viola elección humana.
- Bajar a `>=1` sin seleccionar chat: DESCARTADA, no prueba el flujo de primer uso.
- **ADAPTAR** test para abrir drawer, pulsar `Crear una conversación nueva` explícitamente, esperar a un editor de mensaje, enviar texto local único, recrear y verificar desde Workspace. Es el comportamiento del producto, sin tocar la Activity ni stores.

## B4 — Corrección mínima

Una ruta de test: `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4G0ProductFirstHostAndroidTest.kt`.
Una ruta CI: `.github/workflows/faro-v5-product-first-g0-android.yml` para sustituir el control RED_FIX anterior (dos archivos fijos) por selección **no vacía, subconjunto exacto de seis rutas permitidas** con `last_code_review.result=RED_FIX`, mismo `unit_id` y preflight obligatorio. No ampliar permiso, no invalidar casos PASS ni tocar G15.
Mantener 14 pruebas originales G0 por SHA. CI tras corrección se ejecuta en emulador API35 con datos propios, sin reactivar certificados W10/W11.

## B5 — Auditoría adversarial

No ocultar el fallo mediante assert de UI que nunca se ejecuta; requerir creación por gesto explícito y evaluación real del envío+recreación. Si no existe el botón autorizado, falla. No emitir permisos de otros owners por Chat. Corregir alcance solo la prueba G0 y workflow; si aparece nueva falla del mismo mecanismo, reabrir B2/B3/B5 antes de intentos adicionales.
No repetir Apply/recibos de G15; Finance Apply físico sigue INCONCLUSO y sin autorización.

## B7 — Disposición

`6cf9aa81dbe3`: guardia SUCCESS, compilación/identidad de APK PASS, 13/14 casos Android PASS, **1 FAIL**. Estado formal **RED_FIX** para el mismo unit G0, sin aprobación global, sin test físico ni certificación del producto. B7 nuevo del siguiente SHA obligatorio; permiso READY sigue acotado a seis rutas, writer liberado tras checkpoint documental.
