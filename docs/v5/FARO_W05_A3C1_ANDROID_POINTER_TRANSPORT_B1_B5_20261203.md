# A3C1 · Integrar publicación nativa en el puntero SQL16 Android DEV
Unidad S4_W05_A3C1_SQL16_DEV_ANDROID_NATIVE_POINTER_TRANSPORT. No READY. Base 306c1918e9fbdb5010afc1df269a6c6c47597e27.

## B1 — Evidencia
El probe original confirmó hardlink denegado en API35; 47229113382 B7 2/2 demostró SecureDirectoryStream, SQLite, renameat2 no-clobber e inodo preservado en la variante aislada. Sql16DevExactPointerAppend es el único uso de Files.createLink en Maintenance; estado P2 ya diferencia temporal pre-publicación y puntero siguiente sin temporal. No montar interfaz hasta probar el transporte del puntero real y su reconciliación.

## B2 — Reutilización
Reusar formato P2, regla generación+secuencia, lectura identidad exacta, lease OS y resto del protocolo Linux hardlink B7. V4.4 no aporta esta autoridad. Bionic NDK 28c validado por probe. No instalar en teléfono ni tocar esquema SQLite ni UI en esta unidad.

## B3 — Alternativas
No bajar a Files.move ni verificación no atómica de destino, ni copiar un inode esperado entre hosts. Estrategia explícita inyectada sólo por composición Android v2CoreDev: appId, UID, DEBUGGABLE y V2 OFF; librería ausente falla cerrado. Mantener Linux por defecto. Kotlin captura identidad dev/ino contrastada con SecureDirectoryStream y pathname antes de transferir; C abre una vez el directorio sin enlaces, fstat/fstatat del descriptor y temporal contra esas identidades, valida nombres estrictos, renameat2 RENAME_NOREPLACE, fsync. EEXIST no reemplaza; error incierto no borra registros ajenos. El root sigue protegido por el marcador y FileDevRootLease original.

## B4 — Rutas exactas
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevNoReplacePublisher.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevExactPointerAppend.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevBootstrapCutover.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5Sql16AndroidNoReplace.kt
- v5/app/src/v2CoreDev/cpp/faro_sql16_android_noreplace.c
- v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/S4W05KitchenSql16PointerTransportApi35Test.kt
- .github/workflows/faro-v5-s4-w05-a3c1-sql16-android-transport.yml
El workflow compila ABI x86_64 y arm64-v8a exclusivamente en v2CoreDev; sólo instala en emulador. No producción/stock real/pagos/Auto/Noche. Mantener mismo protocolo de lease, historial y pruebas Linux existentes.

## B5 — Evidencia requerida
GO condicionado al READY y guardia. Usar puntero tipado real con owner y root protegido en API35: observa y conserva el origen, publica siguiente identidad/sequence de modo nativo sin temporal residual, rechaza un destino ocupado sin tocarlo, rechaza snapshot de identidad obsoleta y no considera éxito un corte antes de publicar. Después de publicación con error, reconciliar por nuevo owner y lectura del archivo exacto (no prometer simulación de power loss). Mantener test Linux P2 anterior sin repetir salvo regresión directa. A3C1 no queda cerrado por este paquete: faltan integración/sesiones reales de Cocina en SmartCompra, accesibilidad al 200% y aceptación A3D.
