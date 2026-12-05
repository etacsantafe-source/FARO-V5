# FARO V5 · Core API35 terminal · B7 RED_FIX
## B7 — RED_FIX de compatibilidad del fixture
B6 TEST_ONLY `3ecd9a74edb996cd475615158cbe632e20d88368`, guard 47076115365 SUCCESS, CI 47076115100 job 144147671637 FAILURE. El primer test terminal llegó a escribir el witness del fixture y Android API35 lanzó NoSuchMethodError para java.nio.file.Files.writeString en FaroV5CoreDevRootLeaseApi35Test.kt:61. No ejecutó los dos siguientes. Original 15704453298 ZIP SHA `57a9ae515b1d76ffd492b02636cd8b9e9876b9d4d484e73d9c540766792c0690` contiene sólo prueba adb SDK35: la cadena interrumpió copia de XML, no afirmar PASS ni inventar XML. No código funcional tocado.
## B1
El witness de test depende de API JVM más nueva que el runtime Android de la matriz. Las comprobaciones de sesión ya ejecutadas no bastan para tres resultados originales.
## B2
Reusar Files.write de bytes UTF-8 y readAllBytes como en los fixtures existentes, preserve CREATE_NEW y formato. Sin cambiar proceso, UID, estados, lease/gate, método o APK de shipping.
## B3
Preservar stdout/exit del runner, copiar XML de cada fase antes de detenerse aunque el caso falle. No seguir hacia reinicio si el primer caso no está verde o witness no persiste. No repetir unidades previas ni declarar PASS por SDK35 solo.
## B4 — exact2
- `v5/app/src/g5AndroidTest/kotlin/ar/com/faro/v5/app/FaroV5CoreDevRootLeaseApi35Test.kt`
- `.github/workflows/faro-v5-p1-g1b1-core-dev-root-lease-api35.yml`
Volver a correr el mismo paquete test-only: ningún método ya aprobado en la primera CI. Originales tres XML, APK del artefacto y SDK.
## B5
GO condicional tras guard y READY exact2 de esta unidad. No declarar G1B ni activar producción fuera del TEST_ONLY.
