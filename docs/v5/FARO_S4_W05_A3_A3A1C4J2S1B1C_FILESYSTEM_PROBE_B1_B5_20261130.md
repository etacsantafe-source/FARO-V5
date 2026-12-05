# FARO V5 — W05-A3A1C4J2 · S1B1C sondeo físico de filesystem y concurrencia (B1–B5)

Fecha local 2026-11-30. Rama `work/s3-night-20261102`. Baseline `9c17c90fe1f8d0dbaa059ea966230ca82bda1d84`.
Unidad reservada: `S4_W05_A3A1C4J2S1B1C_ROOT_CAS_FS_CONCURRENCY_PROBE_DEV`.

**Disposición B5: GO únicamente para B6 de CARACTERIZACIÓN TEST-ONLY DEV, sujeto a guardia documental SUCCESS y permiso individual READY de rutas exactas.** NO autoriza src/main ni prueba que S1B1 CAS sea seguro. S1B1 global B5 NO-GO, S1B1C B6/B7 NOT_RUN. S1B1B está cerrado sólo como contrato documental.

## B1 — pruebas que faltan y fuentes

- S1B0 `Sql16LegacyPointerCasCharacterizationT2Test.kt`, blob `08b60339542c8acc4ac5d80bde45fedfa5e76527`, 12 tests nuevos más 11 regresiones (originales 23/23 CI 46336934544), ya documenta **ABA y bypass legacy mismo JVM**. NO repetir esas pruebas.
- S1B1A inventario `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1A_ACTIVE_POINTER_WRITER_INVENTORY_B1_B5_20261130.md`; cinco invocaciones ID-only y publicador sin root lock. S1B1B `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1B_ROOT_OWNER_CONTRACT_B1_B5_20261130.md` decide diseño futuro, sin código.
- `DurableRecordFiles.kt` blob `608097f740bcbabf927db13bc18983e74df81c37` realiza `exists` y `ATOMIC_MOVE`, sin garantía de no reemplazo; `FileActiveGenerationPointer.kt` blob `9b101a489819297ddf70406b990e5e5952de2a7b` compara generación ID, no secuencia.
- `v5/maintenance/build.gradle.kts` blob `b34dd444a36ff307cd6be5874584387af6365b65` ya incorpora JUnit Jupiter/launcher, sin necesidad de dependencias nuevas. Workflow histórico `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b0-cas-characterization.yml` blob `23b4797875732b8e447bc0f66c1b3724a23f14e1` demuestra pasos de preflight, Java 21, XML JUnit originales y evidencia artifact.

**Objetivo específico:** observar los límites reales de FileLock interproceso, CREATE_NEW, ATOMIC_MOVE, lectores de registros incompletos y canonicalización en Linux CI con un árbol @TempDir, **sin implementar un CAS de producción**.

## B2 — reutilización / V4.4

V4.4 no especifica el puntero V5; usarla sólo para referencia UX, sin copiar mecanismo de almacenamiento. Reusar JUnit5 `@TempDir`, gradle `:maintenance:test`, workflow XML y JDK 21 existentes, distinguiendo: (a) hechos de Linux runner, (b) contrato Java abstracto, (c) Android todavía NO PROBADO. Evitar segundo owner y no arrastrar la suite S1B0 nuevamente.

## B3 — opciones documentadas y contraste externo

Fuentes primarias verificadas:
- Oracle Java 21 `FileLock` https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/FileLock.html — advisory en algunos sistemas; el mismo bloqueo no es reentrante por JVM.
- Oracle Java 21 `StandardOpenOption.CREATE_NEW` https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/StandardOpenOption.html — la creación falla si existe y comprueba existencia+creación atómicamente; **la escritura de bytes posterior no se vuelve transaccional por ello**.
- Oracle Java 21 `Files.move` https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/Files.html — destino existente bajo ATOMIC_MOVE es implementation-specific.
- JUnit 5 `@TempDir` https://docs.junit.org/5.14.3/api/org.junit.jupiter.api/org/junit/jupiter/api/io/TempDir.html — directorios aislados por fixture.
- Google Jimfs https://github.com/google/jimfs — sistema de archivos en memoria, útil para modelado pero **DESCARTAR como prueba de comportamiento físico del proveedor Linux/Android**; no añadir dependencia.

Alternativa A: repetir mismo-JVM S1B0 con más asserts — **DESCARTAR** (duplicación). B: simular dos procesos mediante threads — **DESCARTAR como prueba interproceso**, útil sólo para casos puntuales. C: Java 21 subprocess autónomo compilado bajo @TempDir con `ToolProvider.getSystemJavaCompiler()` y `ProcessBuilder`, handshake con timeouts, verificación exacta y terminación en finally — **ADAPTAR/USAR en CI JDK21**, sin añadir archivo src/main ni nuevos paquetes. D: JIMFS o mocks — **REFERENCIA para semántica abstracta, no GO físico**.

## B4 — superficie EXACTA y aceptación binaria del futuro B6

Rutas autorizables (test/workflow exclusivamente):
1. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16RootCasFilesystemProbeT2Test.kt` (NUEVO).
2. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1c-fs-probe.yml` (NUEVO).

Ensayos mínimos, cinco @Test exclusivos con nombres `s1b1c...`:
1. **Interproceso FileLock:** padre tiene root lock real, child standalone en otro JDK process hace tryLock no bloqueante y observa BUSY; tras liberación puede adquirir. Evitar el mismo JVM del S1B0. No interpretar esto como bloqueo de writers que IGNOREN el lock.
2. **CREATE_NEW contendido:** dos procesos intentan crear el MISMO nombre en @TempDir tras barrera; contar exactamente un ganador y un `FileAlreadyExistsException`; archivo ganador no sobrescrito. No afirmar integridad de datos durante escritura parcial.
3. **ATOMIC_MOVE con destino existente:** observar en el runner si reemplaza o falla sin establecer que cualquiera sea universal; registrar outcome y contenido final sin permitir cambios fuera del fixture. Un resultado de reemplazo evidencia insuficiencia de la API para no-replace.
4. **Registro durable interrumpido:** fabricar únicamente en @TempDir un `active-%020d.bin` incompleto/inválido, comprobar que la lectura de FileActiveGenerationPointer rechaza o queda BLOCKED; no atribuirle capacidad de recuperación automática.
5. **Alias de raíz:** crear symlink a raíz @TempDir donde el runner lo permita y comprobar `toRealPath` converge a la misma raíz; no confundir normalización con prueba de inexistencia de hardlinks o reemplazo de lock.

La clase helper Java para subprocess se compilará en `@TempDir` al correr (no se versiona); JDK21 Temurin garantizado por workflow. Child con stdout estructurado `READY/BUSY/CREATED/EXISTS`, timeout acotado, stdout/stderr consumidos, `destroyForcibly` y `waitFor` en finally, sin red, sin entorno host ni secret. Si falla el compilador/JDK, el test debe FALLAR: no SKIP ni supuesto PASS.

Workflow: `push` en rama de trabajo limitado a esas dos rutas; checker exige permiso READY de la unidad EN HEAD^, scope 2/2, gate `faro-protocol-gate.py --mode preflight --head HEAD^` con ambas `--path`; JDK 21 `./gradlew :maintenance:test --tests ar.com.faro.v5.maintenance.Sql16RootCasFilesystemProbeT2Test`, sin tests S1B0; archivo JUnit original exacto 5 tests, 0 errors/failures/skipped, 5 nombres distintos `s1b1c`; artifact XML `if: always()`. El workflow deberá inspeccionar root de salida y nunca instalar APK ni usar Android/G15.

## B5 — auditoría adversarial, permisos y STOP

- Seguridad: cualquier writer legacy no cooperativo todavía puede ignorar root lock; ninguna prueba cambia esto. Un test compilado artificialmente verifica solamente un Linux runner y su provider: no implica durabilidad crash/power-loss, fsync, Android, operación/ticket ni SQL16 ACTIVE.
- Evitar carreras de proceso inestables: barreras, salida estructurada, timeouts/cleanup deterministas. Si faltan condiciones Linux/JDK 21 reales, FAIL/RED_FIX, no relajar aserciones de seguridad.
- Asegurar workspace `@TempDir`, una sola suite nueva, cero `src/main`, cero scripts funcionales, cero DB real, red OFF. Nombres de rutas y unidad congelados arriba.
- Fallos: `ATOMIC_MOVE` puede sustituir destino; clasificarlo como evidencia de NO-GO para esa estrategia, NO como PASS de protección. Si se demuestra comportamiento no esperado en test 1/2/4/5, B7 RED_FIX y detener.
- **GO ACOTADO para preparación/test-only**. B6 sólo después de guard documental y **nuevo permiso READY exact2**; B7 sólo con CI, XML originales SHA, guard verde y writer liberado. No convertir la suite en habilitación de S1B1D/S1B2 ni en certificación de CAS seguro.

Próximo: publicar guardia B1–B5; si SUCCESS, emitir permiso separado test-only exact2 y verificar su guardia; recién entonces iniciar B6. Productive V2, SQL16 ACTIVE, Apply, pagos, stock real y Auto/Noche OFF.
