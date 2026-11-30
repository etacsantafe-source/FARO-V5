# FARO V5 — W05-A3A1C4J2 S1B1 · delta B1–B5 para full-pointer CAS con dueño de root

Fecha local: 2026-11-30. Rama: `work/s3-night-20261102`. Baseline: `88a36fc8d2b56b481425b70be876a3ec20087f0c`.
Unidad de preauditoría: `S4_W05_A3A1C4J2S1B1_FULL_POINTER_ROOT_OWNER_CAS_DEV`.

**Disposición: B1–B5 documentados; B5 = NO-GO para B6 funcional, NO READY.** Esta preauditoría delimita lo necesario para que un cambio futuro sea seguro. No modifica código, puntero activo, journal, bases SQLite, host ni Apply. S1B0 fue sólo caracterización, **NO** certificación de protección. S1B1 B6/B7 NOT_RUN. S1B2 (todos los escritores cooperativos) sigue pendiente. SQL16 ACTIVE, V2 productiva, material writes, stock real, pagos, Auto/Noche OFF.

## B1 — evidencia real del HEAD y contradicción que debe resolverse

- HEAD exacto `88a36fc8d2b56b481425b70be876a3ec20087f0c`. `FARO_CONTINUITY_POINTER.json` declara S1B0 B7 PASS, CI 46336934544 SUCCESS, XML originales 23/23, guard 46336934407 SUCCESS, y cierre de checkpoint en este SHA. `FARO_PROTOCOL_WORK_PERMIT.json` está `BLOCKED`/consumido para S1B0; no habilita S1B1.
- `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileActiveGenerationPointer.kt` (blob `9b101a489819297ddf70406b990e5e5952de2a7b`): `ActiveGenerationPointer` contiene `sequence` + `generationId`, pero `compareAndSet(expectedGenerationId,targetGenerationId)` valida sólo el ID y publica otra secuencia. Se puede usar un `expectedGenerationId` obsoleto tras ABA.
- `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/DurableRecordFiles.kt` (blob `608097f740bcbabf927db13bc18983e74df81c37`): `publish` hace `Files.exists(finalPath)` y luego `Files.move(temporary,finalPath,ATOMIC_MOVE)`; sin exclusión cooperativa del mismo root ni creación no-replace, no es CAS entre procesos. Hace `channel.force(true)` al temporal, pero no hay prueba de fsync del directorio final frente a pérdida de energía.
- `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/GenerationSwitchCoordinator.kt` (blob `d6819bf17b5d45a365908257a31b7e2fdd39006f`): switch, rollback y recover leen o comparan sólo generationId. `ValidatedGenerationActivation.kt` (blob `b5d7e2f25875e4416ca09f26ed39dce4c999f01f`) hereda ese puerto y una admisión booleana no ligada a operationId. **No conectar ninguno a SQL16 por inferencia.**
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household16Evidence2DevJournaledCutover.kt` (blob `54a708b51616d2744ae121b65c0e563da8b7e74d`) sí conserva `channel` + `FileLock` real de `finance9-dev-root.lock`, exige `requireLive()`, C4J1 ticket exacto, operationId, origin full pointer y foreground. Ese lock es **no reentrante**; no crear otra adquisición mientras el dueño lo mantiene.
- Prueba reproducida S1B0: `Sql16LegacyPointerCasCharacterizationT2Test.kt` (blob `08b60339542c8acc4ac5d80bde45fedfa5e76527`) demuestra ABA fuente N → destino N+1 → fuente N+2 y aceptación stale N+3; también mutación legacy durante un root FileLock vigente. Su XML 23/23 no cambia esta condición.

## B2 — comparación, reutilización sin repetir

- V4.4: referencia de experiencia de usuario; no es autoridad para CAS durable SQL16. No copiar un mecanismo de publicación de V4.4 para superar esta auditoría.
- Reusar `ActiveGenerationPointer`, lectura de registros durables, C4J1 como dueño único real de root, ticket `RESTORE` de operación, `MaterialWriteGateQuiescence`, `BootstrapJournalPort`, fase `SWITCH_PREPARED` sólo si se prueba, y fixtures `@TempDir` S1B0.
- Preservar S0B1C2B/C, S1A y S1B0 B7 ya certificados. No volver a correr cadenas completas por rutina. Preservar el puerto legacy ID-only para compatibilidad **pero tratarlo como inseguro para cualquier nueva activación** hasta que S1B2 localice, cierre o migre todos sus llamadores.
- Los cinco almacenes SQLite de Cocina, Evidence≠Reality, recibos y recuperación no se alteran por esta preauditoría.

## B3 — investigación de alternativas y fuentes primarias

Documentación externa revisada:
- Java FileLock (JDK 21): https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/FileLock.html — bloqueos que pueden ser advisory; solapamiento dentro de la misma JVM no permitido. Un writer que ignore el protocolo puede publicar igualmente.
- Java Files.move (JDK 21): https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/Files.html — ATOMIC_MOVE con destino preexistente depende del provider; `exists+move` no garantiza compare-and-set.
- SQLite WAL: https://www.sqlite.org/wal.html y https://www.sqlite.org/isolation.html — transacciones WAL de múltiples bases no son atómicas como conjunto. No confundir root FileLock con un commit multi-DB.

Alternativas:
A. `read()==expectedFull` y luego reutilizar `compareAndSet(expectedId,...)` sin el root owner — **DESCARTAR**: intervalo TOCTOU y bypass demostrado en S1B0.
B. `synchronized` sólo en objeto/companion — **DESCARTAR** para aislamiento entre procesos; no protege propietarios externos.
C. `ATOMIC_MOVE` sin no-replace ni disciplina única de escritor — **DESCARTAR** como prueba de CAS global; puede haber carrera por nombre/sequence.
D. Introducir operación **DEV-only** desde el dueño C4J1 real, sin exportar lease reutilizable, bajo su gate + `requireLive()`, con coincidencia full pointer, ticket/operación/fase/foreground exactos, readback pospublicación y semántica de rechazo — **ADAPTAR** como candidato; NO habilitar mientras los escritores legacy no cooperen.
E. Diseño de directorio con creación atómica no-replace u otro primitivo con semántica comprobada en el filesystem destino — **INVESTIGAR** junto a D para fallas de colisión/durabilidad, sin asumir que equivale automáticamente a CAS de todo el estado.

No requiere dependencia paga, backend cloud, ISO/IRAM ni cambios en app productiva. La auditoría de librerías open-source externas comparables a todo este protocolo y sus licencias queda **pendiente**; no se inventan implementaciones verificadas.

## B4 — contrato único y recorrido mínimo antes de B6

**S1B1 no se puede declarar READY con la superficie actual.** Se requiere descomponer en delta verificable antes del permiso:
1. **S1B1A — inventario READ_ONLY de TODOS los escritores reales de `FileActiveGenerationPointer.compareAndSet`, `ActiveGenerationPointerPort`, `DurableRecordDirectory.publish("active", ...)`, rutas de `GenerationSwitchCoordinator`, recuperación, rollback, Android bootstrap y tests; dejar matriz `ruta → owner → lock/gate → operationId → fase → full pointer`. Marcar NO-COOPERATING si no puede probarse.
2. **S1B1B — contrato de API DEV-only**: no admitir un `FileLock` o callback de «ya estoy lockeado» proporcionado por cualquier consumidor sin comprobar identidad/autoridad real. Preferir método encapsulado en C4J1 o un token de capacidad no falsificable ligado a ese owner, sin una segunda adquisición del mismo lock.
3. **S1B1C — preflight y permiso limitado** para rutas exactas después de nueva auditoría de source, prueba adversarial e inventario; primer código no puede conectar `ValidatedGenerationActivationCoordinator`, SQL16 ACTIVE, rollback, Apply ni material writes. Definir pruebas y flujo original JUnit XML contra el SHA del código.
4. **S1B2 — convergencia de escritores**: hasta que cada vía legacy que puede publicar `active` quede cooperando y probada, el CAS exacto nuevo NO puede anunciar exclusión global ni activar SQL16. Separar aceptación de compatibilidad.
5. **S1C/S1D/S1E posteriores**: admisión por operación, switch/recover/rollback y aceptación global requieren permisos nuevos; nunca heredar READY de S1B0.

## B5 — auditoría adversarial y disposición

Pruebas negativas exigidas antes de cualquier GO limitado: (1) ABA con ID igual y secuencia distinta; (2) otro dueño conserva root lease; (3) mismo proceso intenta lock reentrante; (4) lease revocado/channel cerrado; (5) raíz distinta o symlink/hardlink de lock; (6) operationId ajeno/ticket ausente o modificado; (7) fase journal distinta de autorizada, fase de rollback y materialWritesAccepted; (8) foreground falso/cancelado; (9) gate sin quiescencia; (10) secuencia `Long.MAX_VALUE`; (11) destino `active` duplicado/colisión y fallo atómico; (12) crash tras publicar antes de avanzar journal; (13) lectura en otra instancia y readback full; (14) writer legacy no cooperativo. Todos los tests de mutación deben usar `@TempDir` y respaldarse en XML originales, sin tocar host físico.

**B5 = NO-GO PARA READY/B6** mientras no estén (a) mapa de escritores concreto y exhaustivo, (b) contrato de root owner real y fail-closed y (c) superficies y tests exactos congelados. La caracterización existente *demostró* el bypass, no lo resolvió.

**Checkpoint documental de este turno:** S1B1 B1–B5 DELTA DOCUMENTADO, B5 NO-GO, B6/B7 NOT_RUN. Siguiente: S1B1A auditoría de escritores READ_ONLY. Permiso permanece BLOCKED; V2 productiva, SQL16 ACTIVE, Apply/pagos/stock real, Auto/Noche OFF. La confirmación de guardia y estado remoto del writer debe anotarse por separado después de ejecutar y verificar.
