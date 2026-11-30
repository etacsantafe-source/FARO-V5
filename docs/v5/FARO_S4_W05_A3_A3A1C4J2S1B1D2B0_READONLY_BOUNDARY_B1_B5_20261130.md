# FARO V5 — S1B1D2B0 · puente de observación PRE con dueño root (B1–B5)

2026-11-30. Rama work/s3-night-20261102. HEAD auditado e84c8f8f4ff2a1619904b90a80be7d6096289f19.
S1B1D2B0 es preparación documental de la frontera entre Maintenance y Store/Generation, no un componente implementado.

## B1 — evidencia directa y condición binaria

- D2A cerró B7 PASS DEV: FileSql16DevRootLeaseOwner.kt, blob 060a5c55af8b9921c4ab98bb2ce3bdf3234ee2d4; CI 46416706825 JUnit originales 5/5, guard final 46417242117 SUCCESS. Este owner tiene channel/lease privados, constructor privado, assertFilesystemLeaseLiveDevOnly() y close(); NO getter ni método para publicar.
- D2B B1–B5 y guard 46417528791 SUCCESS en e84c8f8f4ff2a1619904b90a80be7d6096289f19. C4J1, blob 54a708b51616d2744ae121b65c0e563da8b7e74d, aún conserva los raw channel/lease. PRE witness invoca FileSql16WalIntentLedger.observeCanonicalWithBorrowedRootLeaseDevOnly(root,gate,channel,lease,closedDevHost,...), devuelve una scope de inspección durante callback. No conecta D2A. Fuentes y pruebas anteriores no se rehacen.
- FileSql16WalIntentLedger, blob 8133a14a31cd7ab8e6291425ae688fdd8dd81862, líneas 127–154 y 355–415, puede observar un durable INTENT bajo ticket, full pointer SQL15 y cinco-store hashes, pasando un callback a Store/Generation. Un callback arbitrario que recibe capacidad de ejecución bajo root lock NO es de por sí limitación real a sólo lectura; por eso no autorizar una nueva API genérica para CAS.
- DETALLE NUEVO IMPORTANTÍSIMO: FileSql16WalIntentLedger inicializa pointer = FileActiveGenerationPointer(root), layout, journal y records = DurableRecordDirectory(root/bootstrap/sql16-wal-intents) en campos de clase. DurableRecordDirectory, blob 608097f740bcbabf927db13bc18983e74df81c37, init llama Files.createDirectories(directory), tanto para active pointer como WAL INTENT. Por ello, incluso una consulta aparentemente READ_ONLY de un Ledger recién construido puede CREAR estructura de directorios en storage. Hasta probarlo y definir política NO-GO para un bridge físico READ_ONLY con garantía no-write.
- ActiveGenerationStorageLocator y GenerationSwitchCoordinator mantienen dos+ tres CAS ID-only pendientes en S1B2. Nada aquí autoriza SWITCH_PREPARED, rollback o ACTIVE16. Ni guardia de MaterialWriteGate protege frente a otro gate o proceso no cooperativo.

## B2 — comparación V4.4 y reutilización

V4.4 no tiene el root owner V5 ni read-only WAL inspection; UX de V4.4 no se extrapola a autoridad. Reusar los tipos del Maintenance root owner D2A y validaciones existentes, sin exponer FileLock ni duplicar callbacks con poder de mutación. No repetir S1B1C XML5, S1B1D1 XML4, S1B1D2A XML5, W1–W4 ni las suites Household16 B7 certificadas.

## B3 — investigación de alternativas

Fuentes Java21 https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/Files.html (createDirectories tiene efecto de escritura); https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/FileLock.html (lock advisory); Kotlin https://kotlinlang.org/docs/visibility-modifiers.html (internal no certifica comportamiento en runtime). Fuente primaria interna DurableRecordFiles.kt ya verificada.

A) Reintroducir raw FileLock en la interfaz de Store/Generation: DESCARTAR (identidad collage D1).
B) Darle al llamador de C4J1 una función de callback general bajo lease: DESCARTAR como credencial de readonly/no-mutation; no prueba que el callback no escriba.
C) Mutar Ledger para poner un "readOnly=true" sin auditar constructores: DESCARTAR; constructors crean directories.
D) Partir la verificación de ticket/full-pointer/INTENT y la observación física en **fences tipados PRE y POST** dev-only, con dueño root real mantenido en Maintenance y sin exportar lease, y con archivos preexistentes exigidos por contrato antes de construir Ledger: INVESTIGAR para subunidad D2B0B (no implementada).
E) Implementar una nueva consulta on-disk pura sin instanciar DurableRecordDirectory: ESTUDIAR; exige codec, path traversal y read-only flags sin duplicar lógica insegura.
F) Caracterizar primero efectos reales de constructores en @TempDir y conservar tests actuales: USAR como D2B0A (solo test-only).

## B4 — orden mínimo y criterios

- **D2B0A siguiente:** tres pruebas Linux/JDK21 nuevas de constructor sin tocar src/main: FileActiveGenerationPointer.read() sin puntero crea bootstrap/active; FileSql16WalIntentLedger.acquire sin INTENT crea bootstrap/sql16-wal-intents (no se emite INTENT); FileSql16DevRootLeaseOwner.acquire por sí solo NO crea bootstrap (crea su root.lock). Guard + READY exact2 test+workflow, CI XML3, B7 observational, mismo protocolo de siete bloques.
- **D2B0B después:** B1–B5 con resultado de D2B0A: definir precondition directory presence/nofollow, distinguish logical-read-only vs filesystem-read-only, owner validation bounded, y API tipada sólo para comprobar estado de INTENT sin callback/lease, si es posible. No otorgar READY funcional sin pruebas de init y no-mutation y separación de tickets.
- **D2B1 después:** migrar C4J1 adquiriendo exactamente el owner D2A bajo gate original, PRE con fence compatible, POST igual, y conservar comportamiento VALIDATED-only; pruebas afectadas por delta real y XML originales. No hay permiso de esa unidad aún.
- **D2B2 después:** credenciales host y físico path→descriptor, crash/recovery, S1B2 escritores ID-only y S1C fase futura; no confundir resultados de CI Linux con G15.

## B5 — auditoría adversarial y disposición

**B5 NO-GO para bridge src/main**, nuevo API de pointer y migración C4J1: constructor con mkdir oculto, API callback no readonly garantizado, autoridad root raw aún en C4J1, FileLock advisory, alias/symlink/TOCTOU, callbacks closedDevHost falsificables, S1B2 escritores por fuera, no-replace/crash abierto, Android no probado. **B1–B5 documental realizado** y D2B0A test-only preparada en documento separado. No READY/CI funcional heredado. V2 productiva, SQL16 ACTIVE, pagos, Apply, stock real, Auto/Noche OFF.
