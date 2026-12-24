# Asuntos M4C RED_FIX2 exact2 — distinguir composición de visibilidad del drawer
Base 7ea06d4235560d6c470bab4d0fa91b237b8ed9d9, código 38ce52be571444e7f80023c7d14db22a48e6ca06, guardias 51639967128 y 51639991570 SUCCESS. CI 51639967163 productor SUCCESS, c02 FAIL a ambas escalas, c03/c04 NOT_RUN. Sin modificar app.

## B7
RED_FIX. Descargados ZIP originales, CRC y SHA verificados: 100% 17790724549 sha256 8f813c824f0af11edcbe656ce3e20dbfdcad1704b968572d4cdfc6cf26465d10, c02 XML 01dea81ee3619bfc3f1738bb0566d544d31a2d93d58b6306a410ee74a80d0bca; 200% 17790113561 sha256 fe82b0167c00ac94cd01d2ad6847b4cfb2a7baa4739f67d53765338d08ad9017, c02 XML 4b485044dcf483ef51b7e5ad8e35adc4c0e2c80aea3f264ab391332deb466cf3. Ambos nuevo punto línea141, timeout 45000 ms en condición compuesta que exige count(create)==0, query presente y ninguna señal, no se alcanzó comprobación ID. PNG post-failure ya muestra launcher tras teardown, no demuestra estado durante prueba. NO asumir revocación ni atribuir rojo a sistema. C01 2 PASS originales del SHA bf5ad34c preservados y no afectados por cambios de código; aún no B7 global.
## B1
C02 debe distinguir drawer fuera de pantalla pero compuesto, cierre real del drawer, ID reutilizado y revocación real de query. No convertir timeout de predicados compuestos en diagnóstico de producto sin prueba. Separar oráculos y completar la selección distintiva con borrador real.
## B2
Evidencia de patrón canónico existente en S4ChatD13M5IntegratedAndroidTest.newChat(): después de seleccionar, espera count(create)==0 OR onNode(create).assertIsNotDisplayed() en drawer, no exige inexistencia en árbol de semántica. La falla nueva ocurre en la primera parte, no es demostración de que el Radar siga vivo. Prueba previa de P0 reutiliza vacío por contrato. El helper nuevo debe confirmar visible antes de toque y después drawer no visible; verificar por separado mismo ID y ausencia de señales; no alterar app ni consentimientos. 
## B3
No insistir con predicado anterior; patrón probado de D13 M5, comprobación de visibilidad real, wait separado y captura/log diagnóstico previo a cleanup en caso de nuevo rojo. No reducir cobertura; no cambiar protocolo.
## B4
Misma unidad S4_PRODUCT_FIRST_ASUNTOS_M4C_CHAT_CONTEXT_DEV, exact2 ya autorizadas:
- v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4MatterM4CChatRadarAndroidTest.kt
- .github/workflows/faro-v5-product-first-asuntos-m4c-chat-radar-android.yml
Sólo actualizar c02 con helper local drawer interacción visual (assertIsDisplayed antes toque, count==0 OR assertIsNotDisplayed al cerrar), verificar por separado reutilización del ID, revoke, fresh query, borrador y nueva selección distinta. En fallo capturar pantalla antes teardown (nombre b01-before-cleanup ya recogido), log valores semánticos de drawer/query/findings y selección sintética, conservar originales. CI exact2 misma selección 5 pruebas afectadas/no ejecutadas; c01 2 PASS originales conservados sin cambios de helper utilizado por c01. Sin app.
## B5
Guardia D0 SUCCESS → READY separado → guardia preflight → writer. Verificación c02 real ambos font (reuse mismo ID revoca, borrador auténtico y cambio real de ID revoca), navegación/recreate, c03/c04 auténticas; conservar XML fallos y capturas de retry. Si la revocación real falla tras separar oráculo, STOP y diagnóstico de producto antes de siguiente CI, no bajar requisito. Writer RELEASED 4881.
