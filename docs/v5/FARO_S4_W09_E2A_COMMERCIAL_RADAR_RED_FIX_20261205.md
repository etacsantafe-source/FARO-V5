# W09 E2A · RED_FIX de prueba/revalidación de vigencia
Unidad S4_W09_E2A_COMMERCIAL_SELECTED_RADAR_DEV. Código e21d558771b57a6c02b99a3bd39cf852141cb390, guardia 47491933539 SUCCESS. Mantener misma unidad. W04-E nativo 47491933524 SUCCESS. No B7 PASS de E2A.

## B7 — RED_FIX
CI Android 47491933559 FAILURE en prueba real API35, no fallo de Gradle o red. Original 15921048368 rehasheado, ZIP SHA e4985cd2e4e69cba006e503d68c918916510a84bb86246b95c6f87ad15fd99d8, XML SHA 3dda732e9667ba7b4de22350e29da2d4e802090d459b6aefd8f32df41f6921e5: 1 caso, 1 falla, 0 skipped/errors, línea 761 (aviso esperado no visible). En ese recorrido se verificó primero que el registro no vencido no disparaba aviso. Ninguna de las dos revocaciones se certificó en este run.

## B1 — Delta
La prueba entrega un reloj simulado fijo. La rama de vencimiento espera que el tiempo civil acompañe al monotónico con tolerancia 2,5 s, pero ejecuta lecturas de sello completas repetidas entre la toma de tiempo y el render. El caso duró 228 s, por lo que la ausencia del aviso es compatible con esa denegación válida. No asumir que sea el único factor hasta repetir. Reusar AOSP y contratos firmados de la preauditoría E2A.

## B2 — Reutilización
La misma versión ACTIVE, UUID/epoch, dos owner policies, watermark completo leído en fresh() y registro literal único antes de producir el aviso. Hacer un único read de evidencia fresca en la rama de vigencia en el mismo gesto tras las comprobaciones previas, no releer todo el store en cada callback en main. Reusar S4W04CommercialDevTrustedSelectedHost y D4 exacto; la rama de vigencia no muestra el D4 ni sus importes.

## B3 — Alternativas
Android Activity Lifecycle y App Sandbox de E2A sin delta. Ajuste acotado: registrar el instante al completar la lectura de evidencia y vigilar con uptime/tiempo civil y permisos vivos. La alternativa de deshabilitar el fence/timeout para emulador queda descartada. En prueba, anclar el reloj civil simulado al avance monotónico sólo durante la consulta vencida; conservar el caso de historia no vencida y su resultado previo. No usar tiempo real como semilla de una observación histórica.

## B4 — Rutas exactas
- v5/app/src/w04CommercialDev/kotlin/ar/com/faro/v5/app/FaroV5W04CommercialDevTrustedSelectedHost.kt
- v5/app/src/w04AndroidTest/kotlin/ar/com/faro/v5/app/S4W04CommercialOwnerBackedPositiveAndroidTest.kt

Después de un read de evidencia seleccionado fresco y de revalidar ambas admissiones, permitir sólo el hecho fechado de que el límite ya pasó, sin extraer monto. El aviso no convierte un registro histórico en oferta actual. Durante los escasos segundos de UI revalidar root/pin, ambos permits y reloj/TTL; si aparece señal nueva de invalidación, o pausa/fin, retirar. La generación sellada se coteja al leer; no promover una observación puntual a feed vivo. Test usa llamada al W04 owner real y permite 1 más de una ventana de sondeo para cada revocación; diagnóstico visible si vuelve a faltar señal.

## B5 — Puerta
GO RED_FIX sólo exact2 tras guardia y permiso separado. No omitir casos, evitar sobrerreintentos y no flexibilizar la seguridad por un fixture. B7 sólo con XML original sin fallas y SHA nuevo; sin W09 GLOBAL, W10/W11, H4, producción ni nuevos scopes.
