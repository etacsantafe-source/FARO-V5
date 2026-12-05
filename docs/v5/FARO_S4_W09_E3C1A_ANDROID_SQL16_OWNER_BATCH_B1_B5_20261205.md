# W09-E3C1A · Compatibilidad del lote SQL16 en Android DEV real
Unidad S4_W09_E3C1A_SQL16_OWNER_BATCH_ANDROID_TEST_ONLY. No es READY. Paralelo READ_ONLY a diseño del actor de usuario. No montar UI de app ni exponer una factory de autorización pública.

## B1
E3C0 a01c4057823c21791850fbbdf2e144968cddbbd7 pasó 6/6 JVM original 15923823611. El bootstrap Android SQL16 y `FaroV5Sql16AndroidNoReplace` ya fueron aceptados en W05-D/E para Cocina. Android actual `FaroV5V2CoreDevApplication.kitchenDevTicket` sólo se entrega por infraestructura de test validada; no es un permiso de Finance/W04 ni un actor nuevo. Antes de introducir UI comprobar que los puertos y su custodio funcionan en el proceso Android que usa el paquete DEV aislado, con firma/manifest y lógica reales.

## B2
Reusar el export de fixture SQL16 pre-cutover existente y sus verificaciones de bundle/SQLite, `FileSql16DevRootLeaseOwner.acquireExistingAndroidTreeDevOnly`, transport no-replace y las dos decisiones internas E3C0. Selección explícita pequeña y dos decisiones distintas bajo la técnica de test; tap instrumentado no es autenticación humana ni habilita runtime. Fotografiar sólo evidencia original de CI, no leer datos reales ni reutilizar IDs de otro perfil. Comparar SHA exacto de la build.

## B3
Android app sandbox y Activity lifecycle oficiales: un test bajo UID app, Activity nativa foreground y raíz privada canónica `noBackupFilesDir`; no Binder/activity exportada ni mapping de UID como autoridad personal. SQLite WAL sólo para el miembro activo del lease, no copia de otra app. El prólogo de prueba crea su propia raíz aislada, activa solamente el fixture DEV, sólo datos sintéticos y no toca Moto G15 ni SQL16 productivo. Reusar código de bootstrap sin cambiarlo. Descartar instrumentar un host falso o certificar UI que no existe aún.

## B4 — Rutas exactas
- v5/maintenance/build.gradle.kts
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/S4W09Sql16OwnerBatchAndroidTest.kt
- .github/workflows/faro-v5-w09-e3c1a-sql16-owner-batch-android.yml

Export JavaExec test-only por ruta propia de assets, no tocar app, manifest, port, código runtime ni workflows históricos. Generar sólo fixture válido con cuenta, necesidad específica y typed Evidence; comprobar SHA del zip y rutas no alias, fijar full pointer y pin auténticos en runtime, en paquete v2coredev DEV bajo su technical sandbox. Una prueba API35 200%: solicita el lote mediante test instrumentación sobre raíz real, verifica Finance auténtico y Evidence2 seleccionado bajo permisos separados; quitar uno no filtra ni autoriza el otro y no cambia bases/recibos. Verificar cero rutas de escritura en el proceso de lectura; UI/tap de app y lifecycle posterior quedan separados y no se reclaman. XML original y badging de APK DEV aislada.

## B5
GO para prueba/instrumentación exacta sólo tras guardia, READY y preflight. Cualquier nueva UI/issuer public API requiere paquete propio; Test-only no activa producción, root adicional Radar, stock, pagos, APIs, Moto G15 ni archivos de otra app. No declarar W09 global, W10/W11 ni TalkBack hablado. Si falla por encapsulación de los tickets entre módulos, analizar el friend path de tests existente, no hacer público ni ampliar un ticket para que compile.
