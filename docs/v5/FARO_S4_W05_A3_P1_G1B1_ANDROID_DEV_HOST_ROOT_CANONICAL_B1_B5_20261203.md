# FARO V5 · G1B Android API35 · directorio privado del host DEV
## B7 — RED_FIX de S4_W05_A3_P1_G1B1_CORE_API35_TERMINAL_QUARANTINE_TEST_ONLY
B6 `23afca5707e20fb6ac3ece712c722625639006a6`, guard 47077856312 SUCCESS; CI 47077856384 job 144153693393 FAILURE. Original 15705586854 ZIP SHA `8cc8e07adcf3fd00ddd5b13281e8d39059c59950c421b8f45d629c34cdb7f579`, API35: terminal PASS (XML SHA `88baedd08eadd114ec63fd51f63a96dbe6861ea94973cce468bc42f16336b65f`) y reapertura mismo root y pin desde otro PID PASS (XML SHA `1f489e24cadd0dadb845d88dd34fd92f933e40a34c68ecfe980f60b08a148e50`); foreground FAILURE (XML SHA `341f9d82df0ff5043465ce9e2f233289d4122a524e313222f7d72327c24b7167`): DEV root must be a canonical directory, FileDevRootLease.kt:132, al abrir desde noBackupFilesDir. No APK de esta corrida fallida. No marcar terminal B7 PASS global de este paquete ni anular originales rojos.
## B1
En los dos launchers DEV del mismo árbol, noBackupFilesDir es confiable pero Android entrega alias de su ruta privada; no sirve relajar comprobación de la última raíz ni tratar este rechazo como fallo cosmético. Los dos originales que pasaron usan un directorio temporal canónico explícito, por lo que no cubrían el host. S3 integrada hereda la apertura y es el único override rootPath.
## B2
Reusar root/registro FileDevRootLease sin cambio. Resolver sólo el padre confiable del sistema con toRealPath antes de adjuntar el nombre fijo de cada variante; eliminar cero datos, los nombres y sandboxes quedan iguales. La raíz final nunca se dereferencia allí: Authority conserva rejects de symlink final y FileDevRootLease la comprobación de ruta/identidad. No cambio V4.4/main/host shipping.
## B3
No resolver la ruta completa desde el caller (aceptaría alias final), no debilitar SDS, no sumar un segundo lock. El fixture existente usa el mismo namespace real; sembrar SQLite con el lock compartido y cerrarlo antes de lanzar Activity en emulator desechable. Las comparaciones ABA existentes son caracterización explícita del fixture, no garantía contra escritores no cooperativos. Diferencial CI: foreground API35 original y APK del SHA corregido; compile S3 integrada DEV. No repetir terminal/restart ya originales verdes, ni suites certificadas.
## B4 — exact4
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevActivity.kt`
- `v5/app/src/s3IntegratedDev/kotlin/ar/com/faro/v5/app/FaroV5S3IntegratedDevActivity.kt`
- `v5/app/src/g5AndroidTest/kotlin/ar/com/faro/v5/app/FaroV5S3FinalA4OpeningPointerTest.kt`
- `.github/workflows/faro-v5-p1-g1b1-core-dev-root-lease-api35.yml`
Scopes de ruta previos H10/H11/H12/H13/H15 y monitor SQL16 intactos. Publicar original foreground y APK rastreable a este SHA, validar guard y originales. Foreground debe probar scopes revocados al pausar, original no revive, pin alterado A→B→A no autoriza stale.
## B5
GO condicional exact4 tras guardia documental y READY separado. Ningún SQL16 ACTIVE, Apply nuevo, V2 productiva, producción real, pago, stock ni Auto/Noche. G1B sigue sin certificar hasta integrar las evidencias independientes; G2 no permitido antes.

### Continuidad RED_FIX exigida por el guardia
La tentativa documental `d686c71039b893b12e45611fede18d181b718be8`, guard 47079805646 FAILURE, no autorizó ninguna escritura funcional: RED_FIX no permite abrir otra unidad. Se conserva el identificador histórico `S4_W05_A3_P1_G1B1_CORE_API35_TERMINAL_QUARANTINE_TEST_ONLY` de la aceptación pendiente. El sufijo histórico TEST_ONLY identifica el paquete original, no el modo del nuevo permiso. La reparación causal requiere un diagnóstico B1–B5 y un permiso nuevo exact4 del mismo ID para el delta DEV nativo anterior, no reinterpretar el permiso antiguo TEST_ONLY ni tocar guard/gate. Dos originales PASS parciales permanecen válidos; foreground sigue rojo hasta original positivo.
