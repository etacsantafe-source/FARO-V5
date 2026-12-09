# FARO V5 · P0-01A · B7 RED_FIX1 (test Android A03, sin defecto de producto demostrado)
Fecha: 2026-12-08 (Argentina). Unidad: `S4_PRODUCT_FIRST_F2_P001A_CHAT_FIRST_USE_ENTRY_DEV`.
Fuente funcional: `6318a74ad5fc54ab48cdeaa77198ce93c332eb70`.
Guardia del código: GitHub Actions 48204594942 SUCCESS.
CI Android dirigida: 48204595130 FAILURE; la compilación, package/identidad/SHA y el preflight exact3 PASARON.
Artefacto original: 16239000398 (SHA256 del ZIP: be382bf7d0e662fc5535732c9a2a9f47f9f242ced2ff6fb3bf51d463efde9cfe).

## B1 — Evidencia exacta
En API35 se ejecutaron exactamente 6 pruebas de S4P001AChatFirstUseAndroidTest. Cinco terminaron sin fallo. Falló sólo p0cA03BusySelectionPreventsConcurrentCreation con ComposeTimeoutException después de 60000 ms en `press(start and isEnabled())` (test línea 93 / helper 213). El fallo se produjo ANTES de invocar el gesto de creación o la inyección de concurrencia. A01, A02, A04, A05 y A06 completaron. El paso de verificación final de 6 XML se omitió debido al error de Gradle. No es B7 PASS; no demuestra un segundo create ni un bug de producto.

## B2 — Comparación y reutilización
El G0 Activity instala su shell de forma asincrónica tras abrir el owner en onResume; A03 reemplaza la composición por un host sintético con owner fake inmediatamente después de iniciar el Activity, sin primero comprobar que el host real terminó de abrir. Se observó timeout de descubribilidad del CTA, pero el log solo no demuestra si la composición sintética fue desplazada por el open real. A04 hizo una prueba sintética de error sin fallo en esta ejecución. Conservar G0 14/14 y los cinco A01/A02/A04/A05/A06 que pasaron, pero no reutilizarlos como PASS de nuevo SHA.

## B3 — Hipótesis y alternativa
Hypótesis principal falsable: A03 sufre una carrera de test entre onResume/openWorkspaceOnly y la sobrescritura sintética del contenido; esperar la presencia del menú real antes de inyectar la pantalla falsa elimina esa ventana sin tocar la lógica de Chat. Alternativa de cambiar el owner/Activity/producto se DESCARTA sin evidencia de defecto. No se agregará pausa con temporizador ni se silenciará el test.

## B4 — Corrección mínima del mismo alcance
Actualizar S4P001AChatFirstUseAndroidTest.kt para exigir primero `Abrir menú` operativo antes de `showSyntheticEmpty(port)` en A03; misma preparación en A04 para estabilizar la negativa. Mantener los seis métodos y todas sus aserciones de identidad y concurrencia. Actualizar solo el workflow P0-01A para permitir una corrección RED_FIX de las dos rutas TEST+CI (no obligar a tocar la UI productiva de nuevo), verificando `last_code_review.unit_id` y `result == RED_FIX` en permiso padre. Mantener preflight de las tres rutas auditadas, no repetir la suite G0.

## B5 — Adversarial
Riesgo: la espera del menú podría quedar satisfecha por la composición anterior y persistir la carrera. Contraprueba: A03 debe ver CTA habilitada, bloquear segunda escritura durante pendiente y completar exactamente una creación; A04 sigue verificando fallo y puerto ausente. CI API35 debe presentar XML originales 6/6 sin skipped/failures/errors y QA de package, manifest y SHA. Si falla de nuevo la misma hipótesis, volver a investigación B2/B3/B5 antes de otro cambio.

## B7 — RED_FIX
**RED_FIX1 — NO PASS**. Se certifica solamente el fallo exacto, cinco tests terminados sin fallo y guardia funcional SUCCESS. Permiso nuevo READY para la misma unidad debe apuntar a este documento por blob y quedar limitado a las tres rutas previamente autorizadas. El próximo commit funcional, si el preflight lo permite, SOLO podrá tocar test y workflow; NO FaroV5ShellNavigation.kt, G15, W11 ni producción. Continuidad P0-01A hasta 6/6 y B7 PASS independiente.
