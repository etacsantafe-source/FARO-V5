# W05-A3A2 · RED_FIX: mantener exclusión interproceso al autenticar el sello
Unidad `S4_W05_A3A2_SQL16_DEV_HOUSEHOLD_SESSION`, base `8e53b6ce6840b2dd4866f35eea34b6b08a270665`.

## B7 — RED_FIX 6/7, sin aprobar
Guard 47212912577 SUCCESS. CI 47212912747, job 144634723761, FAILURE: `a3SessionReadsKitchenWhileSameRootLockExcludesOtherProcess` detectó que `fcntl.lockf(LOCK_EX|LOCK_NB)` lograba adquirir el candado dentro de la sesión. No es un fallo de compilación ni se relativiza como inestabilidad. XML original 7 tests, 1 fallo, 0 errores, 0 omitidos. Artefacto 15778760805 ZIP `dd692054e2d324466ce16e7d3b466ed02e1e80e33d1d69c18c8ed53288271a72`, XML `67e77ddaaadde2df872296bea8b726e57adae9924720f757b6f4369fdfcc4ddc`.

## B1 — Localización
`Sql16DevBootstrapImage.tree` envía el inode de `finance9-dev-root.lock` a `measure`, que abre y cierra un descriptor adicional. En POSIX el proceso pierde sus record locks de ese archivo al cerrar cualquier descriptor sobre el mismo inode; `FileLock.isValid` no observa esa pérdida. El camino `materialTargetPin` lee el árbol mediante este helper desde dentro del owner. Conservar prueba real externa; no asumir que un registro local prueba exclusión.

## B2 — Reutilización
Conservar `FileDevRootLease` y su validación metadata-only (vacío, regular, sin alias y con fileKey). El sello existente ya usa `Entry(0, sha256(vacío))`. No modificar V4.4, el layout ni el formato persistido.

## B3 — Alternativas
Descartar cambiar de lock, reacquirirlo tras la apertura (ventana insegura y reentrada) o dejar de sellar el nombre. Para la entrada exacta del lock usar tamaño cero, inode, link count, NOFOLLOW y doble estampado sin descriptor de lectura. Para cualquier otro nombre conservar el hash existente.

## B4 — Delta y rutas
El nombre exacto debe procesarse antes de la rama de directorio/mutable; un directorio o lock no vacío falla cerrado. `fileStamp` usa sólo metadatos; se conserva la expectativa del sello con el mismo hash de vacío. El test externo debe rechazar otra adquisición después de cutover, después del fence, después de pin, dentro de sesión y después de cerrar la sesión mientras el owner siga vivo; sólo tras cerrar owner acepta. Ampliar READY exact4 a exact5 para incorporar `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevBootstrapImage.kt`, con guardia posterior; actualizar workflow para ejecutar las mismas siete pruebas con las nuevas aserciones. El resto del paquete y sus restricciones no cambian.

## B5 — GO limitado
Cambiar sólo el tratamiento del lock exacto, el test interproceso y la CI dirigida. Ejecutar las siete pruebas y preservar las anteriores; no reabrir certificaciones históricas ajenas. Este hallazgo invalida una garantía de exclusión para quienes leían el sello por el helper, no los PASS históricos de casos que no la probaron en ese punto. No confundir guardia GitHub con el candado Linux. Sin escritura de negocio ni producción.
