# A3C1 · Android deniega hardlink; probar renameat2 sin sobrescribir
Unidad S4_W05_A3_A3C1_SQL16_DEV_API35_PLATFORM_PREFLIGHT. Base 3d3daf5dcbb2fb84e25ef19d3924b3e6d0a5702b. No productivos.

## B7 — RED_FIX de plataforma; no aprobación
CI 47227438674, XML original 15786086261; ZIP 080f9aadbf8d4348e40782586effadd6a5dd33ce18b2b5b5845e6a4f60649512, XML 76c4339364445aa8211b8755d0337e735e0ef139e469368b168e383fa22f5df8. 1/2: SQLite API35 en WAL y apertura sin crear PASS. SecureDirectoryStream, apertura relativa NOFOLLOW y atributos dev/ino fueron alcanzados; Files.createLink devolvió AccessDeniedException en la caché propia de la app. No se ejecutó la posterior sincronización del directorio en ese test. Es incompatibilidad real, no inestabilidad que permita hacer PASS. Backend SQL16 Linux y prueba histórica intactos.

## B1 — Evidencia
Sql16DevExactPointerAppend publica el puntero con hardlink sin sobrescribir un registro de destino y fsync; Android en la variante aislada rechazó esa primitiva. JNI Bionic renameat2 con RENAME_NOREPLACE está disponible como API a partir de 30; falta probar el syscall y filesystem concretos. Referencia oficial: https://android.googlesource.com/platform/bionic/+/master/libc/include/stdio.h

## B2 — Reuso
Reusar API35 emulado aislado, sandbox propio, los controles de raíz y los casos de mismo inode, NOFOLLOW y WAL. V4.4 no tiene esta autoridad de puntero. No cambiar los casos Linux ni usar permisos Android adicionales.

## B3 — Alternativas
Descartar Files.move ATOMIC_MOVE como no-clobber sin prueba, porque puede reemplazar, y descartar check-then-rename/path fallback. Probar renameat2(fd, basename, fd, basename, RENAME_NOREPLACE) nativo, directorio abierto con O_DIRECTORY/NOFOLLOW, basenames acotados, rechazo de enlaces, fstatat y fsync. Dejar comprobado EEXIST con ambos originales intactos. No es todavía la adaptación del protocolo de crash en producción.

## B4 — Rutas exactas
- v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/S4W05KitchenSql16PlatformApi35Test.kt
- .github/workflows/faro-v5-s4-w05-a3c1-sql16-api35-preflight.yml
- v5/app/src/w05AndroidTest/cpp/faro_sql16_rename_probe.c
C nativo solamente en APK de instrumentación. Variante v2CoreDev API35, sin Moto ni ampliación de permisos. El helper prueba posibilidad, no se conecta a ningún host ni reemplaza aún publicación de punteros. Mantener el NO-GO de hardlink en A3C1.

## B5 — GO de prueba condicional
Ejecutar Android real: destino existente rechazado, fuente intacta; destino libre publica atómicamente conservando dev/inode y sin segundo nombre; symlink rechazado; fsync directorio; no inferir durabilidad ante cortes no probados. Verificar XML original y no declarar UI/Android runtime aceptados, incluso si el probe pasa: la adaptación de publicación/recovery requiere READY propio y conservar garantías de SELinux y CAS.
