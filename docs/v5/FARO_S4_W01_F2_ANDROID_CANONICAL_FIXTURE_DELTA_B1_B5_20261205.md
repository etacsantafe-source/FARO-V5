# FARO S4 W01 F2 · corrección de fixture Android y filtro exacto
Unidad S4_W01_F2_ANDROID_CANONICAL_FIXTURE_SCOPE_DEV · DEV aislado · delta sobre 1df5651887d016daa40d03f56a09bddcb5650108.

## B1 — Evidencia observada
Run 47470859503, intento 2, SHA b5dacf90ae7e8f7022c94ca0a5fcd056a0253b28, job 145533168909: no se repitió HTTP 429; Gradle compiló e instaló en API35. El método W01 `nativeFinanceRecordsAccountsMovementTransferAndBudgetAndReopensReceipts` falló antes de iniciar la UI en `S4W01FinanceIntegratedAndroidTest.kt:40`, `FileDevRootLease.kt:436`, “DEV root must be a canonical directory”. CI anunció dos test, pero el verificador espera solamente el método W01. El método W08 se añadió a la misma clase y ya está certificado por CI W08 47470859516; las ejecuciones comparten una raíz por APK y ambos métodos esperan fixture inicialmente vacío. No usar FAIL del intento como prueba de regresión de dominio ni declarar PASS sin XML del método W01.

## B2 — Reutilización y comparación
Reutilizar del fixture W08 ya certificado `app.noBackupFilesDir.toPath().toRealPath().resolve("faro-v2-core-dev-root")`; la Activity en ese SHA también usa `canonicalNoBackupDevRoot`. Resolver sólo el directorio preexistente del sandbox, no la raíz hija que aún debe crear el flujo y validar el writer. No reescribir comportamiento V4.4: su auditoría P02 no cubre el caso específico del sandbox y el protocolo de V5 exige conservar la guardia canónica. No reabrir W08 ni retocar assertions W01.

## B3 — Investigación primaria y decisión
- ADAPTAR documentación oficial Android del directorio no-backup (https://developer.android.com/reference/android/content/Context#getNoBackupFilesDir()) y Java 21 `Path.toRealPath` (https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/Path.html#toRealPath(java.nio.file.LinkOption...)): resolver el padre real evita el alias pero conserva la comprobación del hijo/lease; no añade dependencias ni egress de producto.
- USAR filtro AndroidJUnitRunner `clase#metodo` (https://developer.android.com/reference/androidx/test/runner/AndroidJUnitRunner) en el workflow W01, del mismo modo que W08 delimita su método. Reduce pruebas no pertinentes y dependencia de orden sin eliminar tests.
- DESCARTAR suavizar `FileDevRootLease` (admisión productiva/symlink) o limpiar paquete/volumen entre casos (borrado innecesario y repetición W08). No añadir infraestructura por el 429 ya superado en el intento 2.

## B4 — Alcance y criterio binario
- `v5/app/src/w01AndroidTest/kotlin/ar/com/faro/v5/app/S4W01FinanceIntegratedAndroidTest.kt`
- `.github/workflows/faro-v5-s4-w01-f2-finance-integration-android.yml`
Cambiar una línea de fixture W01 y selección de método en CI W01. Conservar CI y baseline W08. B6 requiere permiso propio exact2, guardia, preflight y writer. B7 requiere API35 SUCCESS en SHA real, un XML original con sólo `nativeFinanceRecordsAccountsMovementTransferAndBudgetAndReopensReceipts`, hash del ZIP y del XML, sin failures/errors/skips, más guardia SUCCESS.

## B5 — Negativas y STOP
Confirmar diff literal fixture/runner; sin cambios a Activity, ACL, writer, scopes, manifests, root runtime, XML esperado ni assertions existentes. No borrar bases, no reusar un APK local para inferir CI y no publicar PASS si aparece fallo funcional después de arrancar. Mantener bloqueada integración dependiente de W01 hasta que W01 pase; Radar de Asuntos independiente puede prepararse READ_ONLY. GO para corrección TEST/CI exact2 sólo tras guardia del presente documento y READY separado. Producción, V2/SQL16, egress, pagos/stock real, Auto/Noche, H4, main/V4.4 intactos.
