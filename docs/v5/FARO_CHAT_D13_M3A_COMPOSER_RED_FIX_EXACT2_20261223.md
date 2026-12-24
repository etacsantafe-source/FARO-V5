# Chat D13 M3A — RED_FIX exact2
Base d4fce858d24e5aa785c5591daa2a4b18f61c6e68; guard 51481070641 SUCCESS. Código 3c592c6b1d440b1a8ec33864f00a3522eb744781; CI 51480979663 FAILURE.
## B1
Reutilizar contrato B1–B5 exact4 y autorización humana Sentinel_05e1cf1a5a448191b289b4e8697ac09f. Mantener 48dp reales, editor canónico, teclado, conservación de estados. Sin cambio de autoridad.
## B2
XML original 17727090129 ZIP sha256 412252e37b59807a6da53dc33808090ccf68b6692f61964956893a9e99eb0062: e01 font100 FAIL altura real 40dp vs 48dp línea 67; capturas compacta/ampliada presentes. XML original 17726347326 ZIP sha256 6241b8b48ea6f3d0eee93a85090b949de959334ec2df927fc398664e40ad1b65: e01 font200 1/1 XML PASS, Gradle SUCCESS, después FARO_PREBUILT_TASKS_ONLY_CONNECTED_PASS seguido de waiting for device y shell exit1; archivo .installed vacío, post-app/post-test ausentes; captura sent presente. Evidencia de transporte/provenance después de UTP incompleta, NO B7. e02/e03 NOT_RUN.
## B3
Especificar heightIn(min=48.dp) ProductVisual en acciones del compositor (https://developer.android.com/develop/ui/compose/accessibility/api-defaults). No tocar primitiva global ni reducir expectativa. Reutilizar verificador robusto de APK existente en el mismo workflow (path único, tamaño, hash dispositivo, pull/hash, hash local) en vez del pipeline frágil cat, con espera ADB acotada y evidencia, no reinstalar después de prueba ni aceptar ausencia/hash distinto. Mantener verificación posterior estricta app y test, preflight, cuatro XML y capturas. 
## B4
Exact2, subconjunto autorizado:
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5TextComposer.kt
- .github/workflows/faro-v5-product-first-chat-d13-m3a-composer-android.yml
No modificar test ni expectativas, otras rutas, módulos, owners o guardias.
## B5
Repetir e01 font100/200 por cambio de layout y post-provenance; ejecutar e02/e03 pendientes. Dos lanes mismo par APK; conservar rojos originales. Comprobar 48dp, IME, envío único, borrador, Review/UNKNOWN y hash original antes/después. Si transporte persistente o defecto distinto, diagnóstico con artefactos, no reintento ciego.
## B7
RED_FIX de 3c592c6b1d440b1a8ec33864f00a3522eb744781; CI 51480979663, resultados originales 1 PASS/1 FAIL, dos NOT_RUN. No declarar B7 PASS. Siguiente guardia D0, READY exact2 separado, preflight, B6, WAIT_CI, liberar writer. G15/producción/Auto/Noche OFF.
