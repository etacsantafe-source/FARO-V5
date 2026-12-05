# W09-E1B · Entrada contextual de Inicio/Chat a Radar Finanzas DEV
Unidad S4_W09_E1B_FINANCE_RADAR_LOCAL_NAVIGATION_DEV. Diferencial READ_ONLY; no READY. E2A verificado en 4067c617608cf1329f39cb75a9c7c63aad229390, guardia 47493632443, CI 47493632486, XML 15922046392. No se modifica SmartCompra.

## B1
E1A certificado, código e943e76d484dee82ea3da11280b07761edc66257 y CI 47490954093, XML original 15920965570; no repetir su matriz. La consulta es owner-local, actualmente alcanzable desde la entrada nativa de Finanzas. El shell W01 no recibe un radarUiPort; Inicio y Chat tienen el slot de Radar existente pero no pueden acceder al préstamo W01. La navegación no constituye autoridad para cifras. W04 distinto sandbox; no se toca. Alcance humano: lectura DEV, sin nuevos permisos de escritura ni transferencia.
Regresión afectada D1B1C2D 47490954135 sí compiló y ejecutó la instrumentación: fallo en S4W01Finance9SessionAndroidTest:28 antes de abrir la sesión, `DEV root must be a canonical directory`. El archivo de prueba no cambió entre la base y E1A; se crea el temporal bajo el alias Android no canónico de noBackupFilesDir. Corregir únicamente la preparación física del fixture con toRealPath() antes de createTempDirectory, alineado a W01 F2. Mantener NOFOLLOW y el chequeo de runtime, no reintentar el mismo fixture sin corregir. W01 F2 47490954008, D1B0 47490953971, D1B1B 47490954170 y S3 integrada 47490954140 SUCCESS en E1A.

## B2
Reusar el handoff W01 de ticket in-process una vez, host no exportado, validación de paquete/UID/foreground y mismo grafo. Reutilizar el panel E1A, no copiarlo y no emitir nuevo owner. P08 §11 y P02 L09/L10: contextual sin pantalla raíz, no guardar mensaje/valores. El launcher no lee Finance para producir señales.

## B3
App Sandbox y Activity Lifecycle oficiales: abrir una pantalla interna sin extras conserva la frontera; un resultado, deep link de datos, pref persistida o nueva Activity exportada no. Reusar el mismo Session vivo evita abrir segundo grafo, importar/activar Finance9 o usar openLocalChat para fabricar Review o seleccionar una conversación. Si falta el mismo Session, negar. Como la entrada Radar no concede edición, usar modo del ticket interno RADAR_ONLY; la entrada Finanzas histórica conserva su modo normal.

## B4
Rutas exactas:
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevActivity.kt
- v5/app/src/w01FinanceDev/kotlin/ar/com/faro/v5/app/FaroV5W01FinanceDevActivities.kt
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5SurfaceHost.kt
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5RadarPanels.kt
- v5/app/src/w01AndroidTest/kotlin/ar/com/faro/v5/app/S4W01FinanceIntegratedAndroidTest.kt
- v5/app/src/w01AndroidTest/kotlin/ar/com/faro/v5/app/S4W01Finance9SessionAndroidTest.kt
- .github/workflows/faro-v5-w09-e1b-finance-radar-navigation-android.yml

La navegación aparece sólo en W01 y sólo como una acción explícita en Inicio/Chat. La vuelta conserva origen, no publica resultado, no monta acciones de edición ni llama a overview para reconciliar recibos. Cuenta sólo tras click; no regrant por pause/rotation. En una negativa real dar indicación neutral y no abrir. Instrumentación API35 fuente 200%: iniciar sesión DEV legítima, consultar desde Chat y desde Inicio, probar origen y que destino no monta «Nueva cuenta»/«Ingreso o gasto»/Apply, volver y no hay cifras en la conversación, comprobar reinicio de la consulta y proceso. XML original SHA exacto. Regresión D1B1C2D se activa automáticamente por su fixture: exigir sus dos casos en XML original del mismo SHA; no modificar el workflow histórico. No certificar lectura desde el shell: sólo entrada contextual que deja la lectura en el propietario.

## B5
GO limitado después de guardia y READY literal. Inmutables: no W04 en W01, sin datos cruzados, sin apertura/upgrade de otra base por esta navegación, sin auto grant al volver de fondo, sin escribir Reality/Workspace, sin owner principal nuevo. Cualquier futura integración de fuentes necesita un actor de lectura válido en el mismo sandbox o exclusión explícita; E1B no equivale a W09 GLOBAL, ni a W10/W11. H4, producción, pagos, stock, egress, Moto G15 y Auto/Noche fuera del paquete.
