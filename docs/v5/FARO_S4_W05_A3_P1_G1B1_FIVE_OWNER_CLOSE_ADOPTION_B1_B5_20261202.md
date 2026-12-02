# FARO V5 · P1 G1B1 · adopción del cierre comprobable en cinco almacenes

Fuente funcional de la primitiva `adb8ef3c059441c7005acbddc25636d427cb1ba2`. Reutiliza los diferenciales de cierre, liveness y lifetime. Paquete de adopción de propietarios y probes compartidos. Los hosts no adquieren facultad para transferir el lease con este paquete.

## B1 — Rutas de la frontera que faltan
- `FaroV5GenerationStoreGraph.openValidatedV2Internal` controla formato/header, luego corre `requireStrictV2StoreSchemas` (preflight activo o staged), health específico de Reality10/12–15 y en escenarios sealed `RealityFinance9SealedReadPort`. Los streams de formato/header se cierran en su bloque. Las conexiones SQLite de estos probes son adicionales a las cinco propietarias.
- Verificar las ramas de `RealityStore` que llaman directamente Bundled con flags, incl. helper de health y ACTIVE-compatible read, y las dos factories Auxiliary Receipt4. Las cinco conexiones del grafo se crean con Bundled bajo control del runtime, aunque los constructores públicos también acepten un driver arbitrario. Ese driver externo debe conservar semántica inyectable y queda fuera de la declaración de cierre del grafo.
- `openValidatedV2Internal` abre Workspace primero, verifica backup/verificador y entrega ownership a `openStores`. Hoy ambos catches intentan cerrar Workspace. Dentro de `openStores`, los otros cuatro cleanup se intentan en orden inverso y se descartan errores. Al cerrar el grafo, mantiene orden Workspace, Auxiliary, Web, Commercial, Reality. La prueba histórica también demuestra que Reality rechaza close durante transacción, con recuperación por close legacy posterior.
- Los hosts poseen probes y canales fuera de estos puntos comunes. Por ejemplo `SealedCommercialEvidence2SnapshotReader`, los lectores puntuales `RealityHousehold*RowsPort` y las aperturas de raíces de Finance9/Household no pasan todos por este grafo. No extender el resultado a esos callers hasta revisar su adopción y liveness.

## B2 — Reutilización
Usar `ConnectionResourceLifetime` probado y los monitores/flags de cada store. El adaptador local de `SQLiteConnection` delega a Bundled con `prepare` rastreado y un wrapper de statement que delega los métodos de lectura/escritura y controla close mediante la primitiva. El SQL, las opciones sqlite y las dependencias Gradle se conservan. En Evidence la adaptación puede ser compartida por los dos stores, y en Reality por el owner y sus tres probes. `FaroV5GenerationStoreGraph` sigue sin API SQLite. Reutilizar fixtures `stage`, `materializeFive` y `openStoreFiles` en el archivo de caracterización de grafo. V4.4 no provee frontera reutilizable.

## B3 — Cierre y fallo parcial
ADAPTAR utilidades locales mínimas para los tipos SQLite; no crear módulo nuevo ni duplicar estado de la primitiva. Mantener el comportamiento de los drivers inyectados en Evidence, Workspace, Reality y Auxiliary. Cubrir las fábricas Bundled concretas (incluidas las variantes con flags) que efectivamente usa el grafo. Ningún raw handle sale del adaptador. Un fallo dentro del destructor rastreado emite un error tipado `StoreCloseUnverified` que retiene la conexión bajo una referencia fuerte y conserva la causa. Al limpiar uno o varios propietarios tras una excepción primaria, agregar errores de cleanup como suppressed y no perder la causa inicial. Las fallas inyectadas de drivers externos mantienen el contrato de identidad comprobado por Evidence. Resolver responsabilidad única de Workspace al entregar ownership, y sólo marcar su conexión cerrada después de una llamada exitosa.

En el grafo, conservar close legacy best-effort y permitir su reintento de limpieza, pero registrar de forma irreversible la primera incertidumbre y reportarla en la nueva entrada de cierre verificado DEV. Cerrar los cinco owners aun si alguno falla. Exigir Workspace en esa entrada. Una llamada concurrente a la entrada verificada debe rechazar mientras exista otro cierre y no esperar sosteniendo locks de stores. Usar exclusión CAS local del ciclo de cierre; no sostener un monitor de grafo al entrar a Reality, porque Reality puede invocar close desde su transacción. No cerrar ni transferir ningún FileLock en este paquete. Un error tipado puede alimentar el futuro host para revocar nuevas operaciones y retener lease y recursos.

## B4 — Rutas y aceptación
Unidad propuesta `S4_W05_A3_P1_G1B1_FIVE_OWNER_VERIFIED_CLOSE_DEV`. Doce rutas exactas.
1. `v5/kernel/contracts/src/main/kotlin/ar/com/faro/v5/kernel/contracts/StoreCloseUnverified.kt`
2. `v5/evidence/src/main/kotlin/ar/com/faro/v5/evidence/WebEvidenceStore.kt`
3. `v5/evidence/src/main/kotlin/ar/com/faro/v5/evidence/CommercialEvidence.kt`
4. `v5/workspace/src/main/kotlin/ar/com/faro/v5/workspace/ConversationWorkspaceStore.kt`
5. `v5/store/auxiliary/src/main/kotlin/ar/com/faro/v5/store/auxiliary/AuxiliaryDeliveryStore.kt`
6. `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt`
7. `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/ActiveSqlitePreflight.kt`
8. `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/StagedSqlitePreflight.kt`
9. `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityFinance9SealedReadPort.kt`
10. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt`
11. `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraphV2T2Test.kt`
12. `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-five-owner-close.yml`

Criterios dirigidos: grafo V2 reabierto con SQLite real, cinco cierres idempotentes y cero descriptores de DB/WAL/SHM propios en la raíz de prueba; Reality rechaza durante su transacción y close legacy puede limpiar luego sin convertir la incertidumbre en Verified; V1 legacy conserva el camino previo y no alcanza el cierre verificable de cinco; probar negativa de apertura parcial al rechazar la admisión en un propietario intermedio mediante gate inyectado por la entrada staged, primaria con identidad, descriptores liberados y reapertura de la misma generación. Probar agregación de errores con driver inyectado donde existe la entrada, o mediante una prueba interna de la frontera común diseñada para operación de cleanup. CI Java21 dirigida, XML de grafo y regresiones de preflight y Evidence/Workspace/Reality/Auxiliary realmente impactadas. El test de caracterización legacy sigue pertinente para confirmar la semántica preservada, no se cuenta como nuevo.

## B5 — Disposición
GO condicional a B7 de la primitiva, guardia de este delta y READY exacto separado. El veredicto es sólo sobre propietarios/probes compartidos bajo el scope listado. Si la prueba descubre otra ruta SQLite en el opener común, aclarar el delta antes de declarar cobertura. NO-GO para transferir exclusividad del root: integrar Finance9, Household y Android con reserva antes de FileChannel, cierre de probes externos admitidos, retención fuerte y CI API35 antes de G1B certificable. No activar SQL16 ACTIVE, V2 productiva, pagos, stock real ni Auto/Noche.
