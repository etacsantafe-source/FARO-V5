# W09-E2A · Señal comercial contextual DEV · preauditoría READ_ONLY
Unidad S4_W09_E2A_COMMERCIAL_SELECTED_RADAR_DEV. No es READY. B7 de E1A conciliado por CI 47490954093 y XML 15920965570. Sólo el mismo host W04 autenticado, sin transferencia, copia, nuevo originador de grants ni cambios de base.

## B1
HEAD funcional E1A e943e76d484dee82ea3da11280b07761edc66257; W04 F3G sigue B7 de alcance local con Android 45371653822. En las fuentes a este HEAD, openOwnerBackedForTrustedDevHost se invoca sólo desde instrumentación. La Activity de lanzamiento está deliberadamente inerte; no lee ni inicia stores por Intent/onResume. La transacción de inicialización y el fixture de evidencia de pruebas no son capacidades habilitadas para un usuario real. Por tanto una prueba de la nueva señal en el renderer owner-backed sería B7 estrictamente local del componente, no una fuente disponible en el shell ni cierre W09.

## B2
P08 §11 y P02 L09/L10: reutilizar comprobación del registro de evidencia exacto y no importar agregados ni un nuevo owner. El host trusted ya exige dos taps independientes, paquete/UID, pin completo, lease y observación explícita; el renderer recibe un D4 verificado de ese registro, nunca una cotización. Reutilizar la validación de freshness, mismo watermark completo, reglas de procedencia y al acto de seleccionar; no seleccionar el registro más barato ni importar catálogo.

## B3
Android Lifecycle y App Sandbox: host no arrancado/actor ajeno implica no mostrar valor. Alternativa A: ampliar el panel W04 owner-backed únicamente para detectar observación vencida como oportunidad de verificar, junto a observación única seleccionada. Alternativa B: cambiar el launcher para que lea por defecto (rechazada). Alternativa C: integración futura en un único UID DEV con su propio owner/grants por producto, no integrar por puente IPC ni copiar observaciones; requiere diseño y permiso independiente.

## B4
Paquete local exact4:
- v5/app/src/w04CommercialDev/kotlin/ar/com/faro/v5/app/FaroV5W04CommercialDevTrustedSelectedHost.kt
- v5/app/src/w04CommercialDev/kotlin/ar/com/faro/v5/app/FaroV5W04CommercialReviewPanel.kt
- v5/app/src/w04AndroidTest/kotlin/ar/com/faro/v5/app/S4W04CommercialOwnerBackedPositiveAndroidTest.kt
- .github/workflows/faro-v5-w09-e2a-commercial-radar-android.yml
 El panel vigente sólo muestra resultado siguiendo el tercer gesto de selección; incorporar señal sólo si se demuestra expiration del registro histórico sobre reloj civil, origen canónico, read actual con dos autoridades, revisión, ausencia de actualización discrepante y cobertura parcial explícita. No volver a emitir el precio como vigente, no afirmar proyección financiera ni inventar precio faltante. Aceptación API35 al 200%: selección real en store privado, timestamp expirado vs no expirado, prueba de pérdida de permiso Household y Commercial (independientes), nuevo epoch, navegación/pause/reopen, fuente ausente y SKU distinto; probar con test directo que no cambia stock, financiero, ni registros comerciales. Conservar XML original. La condición para el montaje en shell está pendiente de decisión técnica/permiso, no se amplía con este paquete.

## B5
GO para B6 local después de guardia y READY exact4: no emitir un precio, sólo evidencia de que la condición comercial registrada expiró y debe verificarse. Las dos autorizaciones, el reloj verificable y el watermark se revisan al render y mientras la vista esté admitida. El vencimiento se compara con la hora de consulta, no con el corte histórico. Si falta vigencia verificable, no afirmar vigente ni mostrar semáforo verde.

STOP global si los únicos resultados comerciales siguen siendo accesibles mediante composición de test. No concluir W09, W10 o W11 a partir de una vista sin camino de usuario legítimo. Mantener parcial de manera explícita, y verificar si el roadmap permite certificar una exclusión W04 aceptada por humano o si exige integración local DEV nueva; no etiquetar una exclusión como hecho consumado. Props del issuer y paths literal exactos antes de READY. Sin escrituras funcionales mientras otro paquete esté pendiente de B7.

## Handoff W10/W11, sólo lectura
La build s3IntegratedDev actual tiene android.permission.INTERNET por manifest y su workflow exige exactamente ese permiso. Que la prueba integrada S3 esté verde no demuestra DEV S4 local sin salida. En W10 decidir variante local aislada (o matriz con la misma prohibición comprobable) por permiso propio, no borrar/rediseñar Android S3 como parte de W09. Definir aceptación de identidad, exported components y tráfico, no instalar en G15, y no contabilizarlo hasta ejecutado.
