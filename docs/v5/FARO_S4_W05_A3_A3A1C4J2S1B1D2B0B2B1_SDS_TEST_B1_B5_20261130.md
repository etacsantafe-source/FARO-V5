# FARO V5 — S4 W05 A3 · D2B0B2B1, B1–B5: SecureDirectoryStream Linux test-only

Fecha 2026-11-30 · rama `work/s3-night-20261102` · baseline auditado `9e88656ddf649ffcf40b47ee841ca5761cb87a6d`.
Unidad `S4_W05_A3A1C4J2S1B1D2B0B2B1_SECURE_DIRECTORY_STREAM_TEST_DEV`.
**B5 GO CONDICIONAL SOLAMENTE para cuatro ensayos de caracterización Linux JDK21 en @TempDir, exact 2 rutas nuevas de test/workflow; B5 NO-GO funcional.**
No tocar `src/main`, C4J1, ledger, `FileGenerationReplayFence.kt`, `DurableRecordDirectory`, SQLite, main ni teléfono.

## B1 — evidencia, riesgo y criterio binario
- D2B0B2A B7 PASS limitado 3/3 pruebas JUnit originales, código `8d637e7043b328495334f8e97352cada4d795620`, CI `46428962350` SUCCESS, guard final `46429446425` SUCCESS, documento `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D2B0B2A_B7_PASS_REPLAY_PATH_XML3_UNSAFE_ANCESTOR_20261130.md`. Esos tests muestran mkdir en consulta y seguimiento de symlink ancestral. NO repetirlos.
- D2B0B2B B1–B5 documental en `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D2B0B2B_SAFE_READ_PREFLIGHT_B1_B5_20261130.md`; guard `46438805666` SUCCESS en baseline. B5 NO-GO funcional permanece.
- Fuente concreta: `FileGenerationReplayFence.kt` blob `130d05b9203f5cce9273368f38ee124aa8d9e5a2` -> constructor de `DurableRecordDirectory` en `bootstrap/replay-fences`; `DurableRecordFiles.kt` blob `608097f740bcbabf927db13bc18983e74df81c37` -> `Files.createDirectories` en init, sólo inspecciona symlink final. El preflight por rutas con `NOFOLLOW_LINKS` no demuestra resistencia contra renombres concurrentes.
- Pregunta nueva falsable: ¿el provider Linux de `ubuntu-latest` Java21 devuelve `SecureDirectoryStream<Path>` y permite abrir directorios/registro EXISTENTES con `NOFOLLOW_LINKS` *relativo a descriptor anclado*, rechazar entrada faltante y symlinks sin crear archivos y mantener identidad de descriptor tras rename del path?
- Esta subunidad NO evalúa seguridad completa del SQL16, ni compatibilidad Android/G15, ni el flujo `requireBacking`.

## B2 — legado y reutilización
V4.4 sólo aporta comportamiento de interfaz, sin API comparable de `SecureDirectoryStream` ni SQL16. Reutilizar JUnit5/JDK21, el workflow limitado y la auditoría de D2B0B2A como baseline, **sin reejecutar** sus 3 tests, D2A XML5, D1 XML4, B1C XML5, B0A XML3, B0B1 XML3 o suites W1–W4. La prueba de descriptor se construirá con archivos de texto sintéticos, no con generación real, sin registros FARO.

## B3 — soluciones externas investigadas y clasificación
Referencias primarias:
- Java SE 21 SecureDirectoryStream: https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/SecureDirectoryStream.html — **ADAPTAR como hipótesis de prueba**: operaciones relativas al directorio abierto; `newDirectoryStream(relative, NOFOLLOW_LINKS)`, `newByteChannel` sin seguir symlink; depende del provider.
- Java SE 21 Files: https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/Files.html — **REFERENCIA**: `Files.newDirectoryStream` sólo retorna `SecureDirectoryStream` si el provider soporta operaciones adecuadas; no asumirlo en Android ni sustituir por lectura de Path.
- Android SecureDirectoryStream: https://developer.android.com/reference/java/nio/file/SecureDirectoryStream — **REFERENCIA/NO CERTIFICADO**: API presente, soporte efectivo del provider de G15 no medido; cualquier fallback a Paths exige auditoría separada y no puede promocionarse automáticamente.
- Preflight sólo con `Files.isSymbolicLink` / `BasicFileAttributes.fileKey` / `toRealPath`: **DESCARTAR como solución completa TOCTOU**, porque separa chequeo y uso. Guardar snapshots puede detectar cambios, no cerrar la carrera.
- Usar `FileGenerationReplayFence(root).isInstalled` para probar no-mkdir: **DESCARTAR**, ya se observó la creación; repetir el test anterior añade cero cobertura.

Sin paquetes nuevos, servicios ni APIs pagas. OpenJDK/JDK21 y Android ya son plataformas presentes; no se incorpora licencia nueva de terceros.

## B4 — solución acotada y aceptación exacta
Archivos funcionales autorizables únicamente después de guard B1–B5 y permiso READY **independiente**:
1. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16SecureDirectoryStreamAnchoringT2Test.kt` — nueva suite de **4** casos Linux JUnit5 con `@TempDir`.
2. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0b2b1-sds-test.yml` — nuevo workflow limitado a esas dos rutas, preflight en parent READY para unidad exacta, Java21, Gradle `:maintenance:test --tests ...Sql16SecureDirectoryStreamAnchoringT2Test`, verificación XML original EXACTO 4/4, subida de XML incluso en falla.

Casos test-only:
1. **existingTreeNoCreate**: abrir `bootstrap/replay-fences/marker.txt` bajo streams anclados `NOFOLLOW_LINKS`; comparar nombres, atributos `fileKey`, tamaños y contenido antes/después; ninguna nueva entrada.
2. **missingChildFailsClosed**: con bootstrap presente y replay-fences ausente, abrir por descriptor falla `NoSuchFileException`, sin mkdir.
3. **symlinkChildRejectedWithoutTargetMutation**: symlink `bootstrap` hacia directorio sintético en `@TempDir`; abrir con `NOFOLLOW_LINKS` falla con `IOException`, sin creación en el destino.
4. **descriptorRemainsAnchoredAfterRootRename**: con stream de root válido abierto, reemplazar la ruta del root dentro del mismo `@TempDir`; lectura por stream se mantiene en la carpeta original, no en el alias nuevo. La identidad anclada no equivale a autorización de operar tras una revocación: futura API owner debe fallar cerrada al detectar tal cambio.

**Condición de éxito**: guard documental SUCCESS, permiso READY exact2 en commit padre, guard READY SUCCESS, código sólo exact2 en commit independiente con `FARO-UNIT:S4_W05_A3A1C4J2S1B1D2B0B2B1_SECURE_DIRECTORY_STREAM_TEST_DEV`, CI exacta HEAD con XML4 original, revisión B7 independiente y guard cierre SUCCESS. Si falla alguna, registrar RED_FIX y no abrir unidad siguiente. Certificación Linux/JDK21 ≠ Android/G15.

## B5 — adversarial y disposición
**GO condicional sólo test-only** por aislamiento @TempDir, rutas nuevas y ninguna mutación funcional/real. Riesgos residuales: SO/provider sin SecureDirectoryStream, modificación de atime, portabilidad Android, cambio de root, FileLock advisory, TOCTOU en otros callers, 5 CAS ID-only, no-replace y recuperación. El test debe fallar si el provider no soporta streams anclados: no enmascarar fallo con skip/assumption.
**NO-GO absoluto para lector funcional, PRE/POST, C4J1, SQL16 ACTIVE, V2 productiva, Apply/pagos/stock real, Auto/Noche, G15.** El permiso heredado D2B0B2A está BLOCKED y no da autorización. Tras B7, el siguiente paso razonable será auditar diseño de lector no-mutante y su integración como unidad funcional **separada**, no permitirla por el PASS de caracterización.
