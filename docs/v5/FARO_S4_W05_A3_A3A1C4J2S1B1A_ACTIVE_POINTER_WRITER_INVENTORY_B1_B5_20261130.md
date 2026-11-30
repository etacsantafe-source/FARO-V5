# FARO V5 — S1B1A · inventario de escritores del puntero ACTIVE (B1–B5, sólo auditoría)

Fecha local: 2026-11-30. Rama `work/s3-night-20261102`. Baseline SHA `0c796035698b422d2e01efe80949072121399ff9`.
Unidad documental: `S4_W05_A3A1C4J2S1B1A_ACTIVE_POINTER_WRITER_INVENTORY_DEV_READ_ONLY`.

**Disposición:** inventario estático de la ruta compilada de `maintenance` terminado para 285 archivos fuente del HEAD (38 maintenance, 79 store/generation, 132 app, 36 platform/android); auditoría de escritura funcional S1B1 **B5 NO-GO**, permiso `BLOCKED`, B6/B7 funcional `NOT_RUN`, **sin READY**. Este B1–B5 no constituye seguridad certificada contra writers ajenos al protocolo, reflexión o modificación directa externa de archivos. No se modificó código funcional, SQL ni el teléfono.

## B1 — fuentes, alcance y hallazgos

### Reproducción y base certificada

- S1B0 está B7 PASS **únicamente de caracterización**: SHA código `c62d2b1c405da6dcc3b3b0f8b1e67d20824db762`, guard `46336934407` SUCCESS, JVM originales 23/23 CI `46336934544` SUCCESS y commit documental `88a36fc8d2b56b481425b70be876a3ec20087f0c`. Demostró publicación ID-only stale tras ABA y bypass bajo FileLock ocupado, **no solucionó el fallo**. No repetir.
- S1B1 delta anterior `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1_FULL_POINTER_ROOT_OWNER_DELTA_B1_B5_20261130.md` blob `fb3288c07010ac53e9c15523ffa93aff120b990e`, guard `46394077410` SUCCESS y checkpoint `0c796035698b422d2e01efe80949072121399ff9`. Decisión B5 NO-GO.
- Inventario ejecutado sobre Git tree `0c796035698b422d2e01efe80949072121399ff9`, 3.782 entradas; se revisaron por coincidencias de `FileActiveGenerationPointer`, `ActiveGenerationPointerPort`, `GenerationSwitchCoordinator`, `finance9-dev-root.lock`, `pointer.compareAndSet`, `DurableRecordDirectory` y adquisición `FileChannel/tryLock` los **285 archivos Java/Kotlin src/main** de los únicos cuatro módulos que importan Maintenance según Gradle: `maintenance`, `store/generation`, `app` y `platform/android`. Se comprobaron los 25 `build.gradle.kts` del árbol para determinar dependencias: ninguna otra unidad compilada declara dependencia directa de Maintenance. La inspección textual no excluye reflexión, scripts, archivos generados, código ajeno, permisos de SO o un acceso por path sin importar los tipos. No es prueba dinámica ni B7 de seguridad.
- `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileActiveGenerationPointer.kt` blob `9b101a489819297ddf70406b990e5e5952de2a7b`: `read()` verifica `sequence`; `compareAndSet(expectedGenerationId,targetGenerationId)` sólo compara ID (líneas 58–79) y llama `DurableRecordDirectory.publish` (línea 80), **sin root FileLock**. Un método `addChangeListener` de proceso no protege entre procesos.

### Matriz de escritura DIRECTA del puntero (cinco invocaciones más el publicador)

| Clase / líneas | Ruta | Precondición que usa hoy | Riesgo / estado |
|---|---|---|---|
| `ActiveGenerationStorageLocator.kt:70`, blob `1cae283898540c1aca167c2574d9721419ba51e3` | Primera inicialización | expectedGenerationId=null; `@Synchronized` de instancia | Publicación sin lease raíz verificado |
| `ActiveGenerationStorageLocator.kt:135`, mismo blob | Recuperación de bootstrap inicial | expectedGenerationId=null; no mantenimiento previo | Publicación sin lease raíz verificado |
| `GenerationSwitchCoordinator.kt:36`, blob `d6819bf17b5d45a365908257a31b7e2fdd39006f` | `switch(operationId)` | journal SWITCH_PREPARED, expected previous **ID** | ABA después de comprobar ID, falta owner root |
| `GenerationSwitchCoordinator.kt:94`, mismo blob | `rollbackToPreviousIfEligible` | expected target **ID** | Reversión no garantiza puntero exacto |
| `GenerationSwitchCoordinator.kt:174`, mismo blob | `recover` de ROLLBACK_PREPARED | expected target **ID** | Recovery también hereda CAS legacy |
| `FileActiveGenerationPointer.kt:80`, blob `9b101a...` | `DurableRecordDirectory.publish("active",sequence,bytes)` | check previo solo en caller | Publicador final común, sin fence interproceso |

**Matiz crítico del bootstrap:** `ActiveGenerationStorageLocator.ensureInitialGenerationAndGetDirectoryUnderFinance9DevLease` (líneas 23–34) comprueba sólo que `finance9-dev-root.lock` es archivo regular y de longitud cero: **no exige FileLock vivo ni identidad de owner**. `@Synchronized` es del objeto, no control de CAS global. La política de bootstrap por primer arranque puede justificar un contrato separado para NULL; no debe heredar autorización de S1B1 FULL pointer.

### Matriz de escritores INDIRECTOS (comparten el coordinador vulnerable)

| Invocador de `GenerationSwitchCoordinator` | Evidencia | Dueño/lock verificado |
|---|---|---|
| Android `FaroV5MaintenanceRuntime.kt` (dos usos en activación y reset) | blob `a39960af29569edbafc6a8d3ebd34c18d5b724bb`, aprox. líneas 136 y 168 | Material quiescence presente; **no adquisición de root FileLock en esa clase**. V2 productiva OFF |
| `FaroV5Finance9DevCutoverOwner.kt` | blob `a3febb682991cb98e67359a7d08d5f4118476219`, línea 134 | Presupone lease exclusivo del caller; no prueba root lock en el propio owner |
| `FaroV5Household10DevCutoverOwner.kt` | blob `edd6835ad47a6950df946352d8d50c87776fafdf`, línea 139 | `assertExclusiveClosedDevHost` callback provisto; requiere evidencia del caller |
| `FaroV5Household11DevJournaledCutover.kt` | blob `a1b094c75048c2eb84a055a104deccc9a696911c`, línea 320 | Canal + FileLock mantenidos por owner DEV, método acquire línea 476+ |
| `FaroV5Household11Evidence2DevJournaledCutover.kt` | blob `7be8bf6c49c4ad58e677cf32b9cccd8156cdc41f`, línea 345 | Canal + tryLock raíz; cierre DEV y gate |
| `FaroV5Household12Evidence2DevJournaledCutover.kt` | blob `b46b99520b05165e57825ce1f73b2029bb738c42`, línea 205 | Canal + tryLock raíz en acquire |
| `FaroV5Household13Evidence2DevJournaledCutover.kt` | blob `53551831015c4711c90dba58b266d747d3d76f19`, línea 247 | Canal + tryLock raíz en acquire |
| `FaroV5Household14Evidence2DevJournaledCutover.kt` | blob `9de55b68e62cbf97d5acd21198f208e6addbfd34`, línea 220 | Canal + tryLock raíz en acquire |
| `FaroV5Household15Evidence2DevJournaledCutover.kt` | blob `4a96313f7c4e49514d2e68bc025abc41e77d42e0`, línea 287 | Canal + tryLock raíz en acquire |
| `FaroV5Planning8DevCutoverOwner.kt` | blob `c9d3012186b2d28ed5dbddd81e065404fe9ae57b`, línea 149 | Quiescence compartida solicitada, **sin root FileLock explícito en esa clase**, owner no montado en Android según comentario fuente |

La matriz enumera los **llamadores tipados del coordinador encontrados en los cuatro módulos**. Mantener separados `RESET`, RESTORE/MIGRATION, bootstrap inicial y recobro; ninguna de estas rutas obtiene permisos de S1B0.

### Lectores, bloqueos y rutas que NO publican el puntero

- `FaroV5ActiveGenerationGraphOwner.kt` blob `d690f6ea59c6f94ad5c3e9dd966542b43994ad73`, `FaroV5CompositionRoot.java` blob `dc9a4e75ee4e30f8909296c53603e6e5f01e5a4e`, diversos `FaroV5GenerationStoreGraph` y bindings `App` consumen el puntero o verifican `read()==pinned`; **no se encontró invocación directa del CAS** en estos bindings. No atribuirles capacidad de publicación por ser lectores.
- `FaroV5Household16Evidence2DevJournaledCutover.kt`, blob `54a708b51616d2744ae121b65c0e563da8b7e74d`, conserva `channel` y `lease` auténticos, `requireLive()`, journal VALIDATED, ticket exacto, foreground y lectura del full pointer; no ejecuta switch SQL16 productivo. Su `FileChannel.tryLock` está en líneas 440–460.
- `FileSql16WalIntentLedger.kt`, blob `8133a14a31cd7ab8e6291425ae688fdd8dd81862`, sabe validar lease prestado C4J1 y hacer observaciones WAL; sus `records.publish` son **intent ledger**, NO `bootstrap/active`. `FileBootstrapJournal`, `FileGenerationReplayFence` y `FileStorageGenerationLayout` usan otras rutas del mismo helper durable; no son directamente `active`.
- `DurableRecordFiles.kt` blob `608097f740bcbabf927db13bc18983e74df81c37`: `Files.exists` seguido de `Files.move(ATOMIC_MOVE)` **no tiene compare-and-set global**. Es compartido por journals y registros; no modificar genéricamente sin un delta separado de regresiones.

## B2 — comparación V4.4 y activos reutilizables

V4.4 no define el control del puntero V5 y sólo se conserva como referencia de UX. Reusar full `ActiveGenerationPointer` y `FileChannel/FileLock` auténticos, C4J1 root owner, `MaterialWriteGateQuiescence`, ticket/restauración tipados, phase policy S1A, S0 PRE/POST y regresiones XML históricas. No repetir S1A, S0, S1B0, W1–W4, A1/A2E; no copiar el owner C4J1 para re-adquirir su mismo lock dentro de una llamada.

## B3 — alternativas (documentación externa validada)

- Java 21 `FileLock`: https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/FileLock.html — puede ser advisory; locks solapados dentro de JVM no admitidos. **USAR como parte de protocolo cooperativo**, no como prueba de exclusión universal.
- Java 21 `Files.move`: https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/Files.html — comportamiento al mover con ATOMIC_MOVE hacia destino existente es implementation-specific. **DESCARTAR `exists+move` como CAS interproceso probado**; investigar publicación no-replace y durabilidad de directorio.
- SQLite WAL: https://www.sqlite.org/wal.html — no promete atomicidad conjunta para múltiples bases adjuntas bajo WAL. **REFERENCIA** para recuperación, no sustituto del CAS del puntero.

Alternativa A: parchear `GenerationSwitchCoordinator` para comparar full pointer sin obligar a todos los writers al mismo root owner: **NO-GO** por TOCTOU. Alternativa B: encapsular un CAS DEV-only en el dueño C4J1 existente y migrar los writers relevantes de modo gradual: **ADAPTAR**, sólo con permiso de prueba aislada y sin activación. Alternativa C: rediseñar toda la persistencia/gen `DurableRecordDirectory`: **DESCARTAR por alcance y riesgo** sin auditoría independiente. Alternativa D: primero introducir contrato/fence común para bootstrap y rutas legacy, más publicación no-replace comprobada: **INVESTIGAR** con ensayos JVM crash/collision/interprocess en unidades separadas. Sin APIs pagas.

## B4 — separación por unidad: delta siguiente

1. **S1B1B CONTRACT B1–B5 (NEXT)**: documentar contrato de `ExpectedFullPointer`, owner prestado sin forge, operation/ticket/phase/foreground, readback+sequence, fase null inicial diferente y denegación con root lease perdido; matriz de métodos/rutas EXACTA, sin implementación.
2. **S1B1C fixture DEV mínimo** sólo después de guard y READY test-only independiente, con adversariales `@TempDir`, ABA, lock ajeno/closed, no-replace y dos instancias/2 procesos, sin `src/main` ni activo SQL16. No convertir suite de caracterización en certificación global.
3. **S1B1D API exacta root-owned** únicamente después de PASS de B1B/C y nuevo permiso individual para src/main exactos; no conectar a GraphOwner, Coordinator, host, reset ni recovery todavía.
4. **S1B2** migración/cerco de TODOS los escritores de bootstrap y coordinadores; `GenerationSwitchCoordinator` y mantenimiento Android requieren auditorías propias y compatibilidad histórica. S1C/S1D/S1E sólo después de fases anteriores.

## B5 — auditoría adversarial y NO-GO

Riesgos constatados: (1) bootstrap inicial tiene escritura sin lock realmente probado; (2) coordinador tiene tres puntos ID-only para switch/rollback/recovery; (3) `Planning8DevCutoverOwner` e `FaroV5MaintenanceRuntime` no prueban FileLock en su propio código; (4) `Finance9DevCutoverOwner` y Household10 delegan contrato al llamador; (5) múltiples owners con lock real aún pueden ser eludidos por writer legacy; (6) `DurableRecordDirectory.publish` no garantiza CAS universal; (7) seguridad física de writers de fuera del proceso o rutas por filesystem no certificada.

Negativas futuras: stale full pointer con ID igual, bootstrap null simultáneo, expectedId sólo, raíz distinta, lock forged/revocado, owner ajeno, reentrancia JVM, foreground retirado, journal/ticket de otra operación, fase equivocada, `materialWritesAccepted=true`, rollover `Long.MAX_VALUE`, colisión de secuencia, crash después de publicar antes del journal, proveedor de ficheros que reemplaza destino, lector concurrente, proceso no cooperativo, recuperación/rollback idempotente. Aceptación sólo con XML originales del SHA de cada unidad, guard de protocolo SUCCESS y permiso específico.

**Cierre documental S1B1A B1–B5:** ruta tipada de publicación inventariada; **NO-GO para READY/B6 de S1B1 real** hasta diseño de CAS root-owned y cerco S1B2. Esta revisión no ejecutó JVM, Android API35, G15 ni pruebas de concurrencia. Prohibidos SQL16 ACTIVE, V2 productiva, pagos, stock real, Apply, Auto/Noche. Siguiente `S1B1B`, B1–B5 contract-only.
