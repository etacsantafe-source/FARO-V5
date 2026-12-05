# S4_W08_C_FINANCE_ANDROID_GLOBAL_DEV scoped repair

## B7
RED_FIX. Código 487288f8f12d8e261cd02b3ba1ec226ed62709d4; CI 47468867923 FAILURE; guardia 47468867883 SUCCESS. JVM/SQLite verde; Android falla ANTES de abrir el recorrido: FileDevRootLease exige root canónico. La nueva fixture en línea 155 pasó noBackupFilesDir sin resolver su alias Android. El launcher ya usa noBackupFilesDir.toPath().toRealPath().resolve(nombre); aplicar la misma normalización sólo a la nueva prueba. No aflojar la custodia ni cambiar código productivo.
Ruta exacta a corregir: v5/app/src/w01AndroidTest/kotlin/ar/com/faro/v5/app/S4W01FinanceIntegratedAndroidTest.kt. No se declara PASS.
