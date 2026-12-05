# FARO V5 · G1B Android host real · RED_FIX de CI heap
## B7
Unidad `S4_W05_A3_P1_G1B1_CORE_API35_TERMINAL_QUARANTINE_TEST_ONLY`, B6 DEV nativo `b42d924bf3099bb52c03881d1af88896d73127b9`, guard 47080622695 SUCCESS; CI 47080623688, job 144163291904 FAILURE en compile pareado S3. :app:mergeExtDexS3IntegratedDev DexArchiveMergerException y :control:compileKotlin ClasspathEntrySnapshotTransform Java heap space, múltiples dependencias. La etapa foreground no ejecutó. No hay XML/APK utilizable del SHA, no PASS ni tocar producto. Dos originales API35 15705586854 PASS parciales desde 47077856384 quedan conservados. Triggers históricos de rutas compartidas: excluir fallos de preflight de permisos de otras unidades; W01 obtuvo HTTP429 no fallo funcional en los logs (no solicitar rerun de históricos).
## B1
S3 assembly previo consumió heap de Gradle antes de la prueba útil; el comando agregado no usó los límites del runner API35 que sí están probados. Ningún log implica fallo nuevo del runtime.
## B2
Reusar la tarea de compilación Kotlin S3 (incluye ambas clases anfitrionas), no hacer un segundo empaquetado completo o volver a compilar/ejecutar suites certificadas.
## B3
Dar a Gradle el heap acotado probado en runners Android y correr primero foreground. Generar y conservar original foreground/API35/APK antes de compilar S3; mantener status fail si alguna evidencia obligatoria no pasa.
## B4 — exact1
- `.github/workflows/faro-v5-p1-g1b1-core-dev-root-lease-api35.yml`
Mantener unit-id vigente y los mismos dos delta de Activity sin cambios, aserciones API35 y preflight de la ruta única real. Exigir 1 original foreground, APK+SHA+SDK, compilación S3 de Kotlin y guardia. No repetir terminal/restart verificados.
## B5
GO condicional tras guardia documental y READY exact1 mismo ID. Sin autorización de otro código ni AI/pagos/stock real/SQL16 ACTIVE/producción/Auto/Noche. G1B queda abierto hasta originales.
