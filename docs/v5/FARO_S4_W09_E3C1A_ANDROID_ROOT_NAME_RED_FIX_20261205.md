# W09 E3C1A · RED_FIX del nombre físico del fixture Android
Unidad S4_W09_E3C1A_SQL16_OWNER_BATCH_ANDROID_TEST_ONLY. Sin cambio runtime.

## B7 — RED_FIX
SHA 786dd7da0f8a7ed6a2edb3218887695d7c83ab3e, guardia 47500042051 SUCCESS. CI 47500042047 compiló, generó fixture auténtico y corrió Android API35. Original 15923843659, ZIP 4b21e4b621803591f01b61f909f7b96fc1a6f02eaa28b90e27892e45cad25ed9, XML bc34005d7492825a27e2c0f036d16dc1dbff0fbffb7a42af4485c2b66a0f042c: 1 test, 1 FAIL antes de abrir custodia; no se ejecutaron lecturas. Línea 57, Sql16DevPointerRoot.requireProtected devuelve «Expected canonical isolated SQL16 DEV root».

## B1
La raíz padre ya es canónica, pero el nombre temporal nuevo utiliza `faro-w09-radar-test-` fuera del prefijo reservado `faro-p2-sql16-` que requiere el lease protegido. El fixture W05 que funciona crea esa raíz con el prefijo reservado y expande el marcador ya sellado.

## B2
Reusar el namespace protegido y el mismo padre privado, no reescribir el marcador, no marcar una raíz externa como DEV, no cambiar Sql16DevPointerRoot ni el port.

## B3
No relajar NOFOLLOW, pin, app sandbox o premisas del lease. Corregir únicamente el nombre de la carpeta local de prueba con el prefijo preexistente; Android/WAL referencias de C1A sin delta. El error evidencia defensa activa, no fallo comprobado de Finance/Commercial.

## B4 — Ruta exacta
- v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/S4W09Sql16OwnerBatchAndroidTest.kt

Fixture de tamaño acotado y el mismo marcador firmado. Repetir CI dirigida API35; mantener afirmaciones de ambos scopes/read-only y cobertura. No cambiar workflow, ya acepta corrección exacta con igualdad literal. No sustituir evidencia original.

## B5
GO RED_FIX párrafo exact1 tras guardia, READY y preflight. E3C1B posterior requiere B7 verde de C1A. No shell/actor/writer productivo ni G15.
