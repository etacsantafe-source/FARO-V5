# W09 E3C1C · Decisiones nativas y lectura SQL16 desde IO · DEV
Unidad propuesta S4_W09_E3C1C_NATIVE_TO_SQL16_READ_FENCE_DEV. C1B comprobado: d41df73bcb14ff416dccce855b5669bec21b30ce, CI 47501985863 original 15925147207. No READY ni emisor público. No activar UI Inicio/Chat en este delta.

## B1
E3C0 probó lote y E3C1A Android probado con decisiones de fixture, mientras C1B depende de la lectura del XML original de botones. El código C1B vive en el hilo principal y su dato es consentimiento, no permiso sobre SQLite. El lector activo usa otro hilo y lease real. Falta demostrar que un gesto válido exacto conserva liveness al consultarlo en IO y que no sobrevive separadamente a cambios del propietario o pausa.

## B2
Reutilizar los comprobadores de app/UID/foreground de C1B, tokens de selección actuales y el backend aun interno E3C0/E3C1A, sin nuevo interface de permisos público. Exponer sólo un fence efímero desde el consumo acordado del host, no compartir Button/Activity en el lector ni datos entre apps. Finanza de otro importe/moneda fuente no actual. Mantener read-only y no retener handles después de liberar el owner.

## B3
Android Activity Lifecycle y App Sandbox oficial, y aislamiento de lectura SQLite bajo lease ya adoptado. Transmitir a IO únicamente token por referencia y tiempo monotónico, observado en main y luego consultable sin tocar una vista ni pedir a main un callback sincronizado. Hilo principal invalida antes de desmontar, usando estado atómico de referencias para cada decisión. Evitar temporizador de auto-renovación, cache de snapshots sensibles y fallback a grant de otro owner. No módulo público ni bind SDK privileges; en test se usa puente interno con friend/suppression de tests, no código shipping con ese bypass.

## B4 — Rutas exactas candidatas
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W09Sql16NativeRadarReadConsent.kt
- v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/S4W09Sql16OwnerBatchAndroidTest.kt
- .github/workflows/faro-v5-w09-e3c1c-native-to-sql16-read-fence-android.yml

Agregar fence por selección real existente consultable en IO (captura en main). Usar atomics y volver a comprobar testigo técnico y full pointer/epoch; retomar consentimiento sólo con otro gesto. Desconectar un control o pausar invalida antes de la siguiente lectura, sin promover otra. Android API35 al 200% sobre fixture real: tras sólo el gesto Finance, el backend devuelve saldo al corte y no W04; añadir necesidad sin producto sigue sin W04; añadir producto muestra entrada exacta. Revocar luego en pausa y comprobar ambos en IO denegados sin nuevo token ni mutaciones. Si se revalida ruta C1B previa, conservar su test por cambio en consentimiento. CI por SHA y XML originales. Sin publicar cifras al Chat, actor externo no recibe resultado.

## B5
GO sólo si C1B comprobado y guardia/READY exact3 aplicables. Este alcance prueba el enlace interno host autorizado→fence→lectura y su revocación, no licencia el launcher normal para inicializar otro root o que la app instale un fixture. El montaje real necesita autorización de usuario/actor con propio B5, selección real y UI existente. No declarar W09 global, W10/W11, Moto G15, ni pagar/activar nada.
