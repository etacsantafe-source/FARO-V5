# FARO V5 · P1 G1B1 · límite de dependencias de la primitiva de cierre

Base `c81ddb58282fd4ca12458b37bdc8510f9b444d21`, guardia 46822433426 SUCCESS. Actualiza el diseño y las rutas de `FARO_S4_W05_A3_P1_G1B1_SQLITE_STATEMENT_LIFETIME_B1_B5_20261202.md`. Conserva su evidencia nativa, inventario y restricciones.

## B1 — Dependencias verificadas
`v5/build.gradle.kts:v5StructuralCheck` mantiene una lista literal de proyectos y las dependencias permitidas para los owners. Evidence además rechaza imports de `ar.com.faro.v5.store.`. Agregar `:store:sqlite` como en el diseño anterior exigiría modificar varias fronteras ya fijadas. Los cuatro módulos que implementan los cinco stores ya dependen de `kernel:contracts`, que exige cero dependencias de producto y no acepta tipos SQLite.

## B2 — Reutilización
Los contratos pueden contener un mecanismo de vida de recursos JVM basado en `AutoCloseable` y `synchronized`, sin imports ni librerías SQLite. La prueba con Bundled 2.7.1 vive en `store:reality`, que ya declara las dependencias y contiene los preflights nativos; las futuras adaptaciones de interfaz permanecen en los owners. Se mantienen gates, orden de locks, `.use` y el contrato de destructor registrado en el diferencial anterior.

## B3 — Decisión revisada
Usar `ConnectionResourceLifetime` con un monitor, contador de recursos vivos y un estado irreversible ante fallo del destructor. Recibe el cierre de la conexión como callback y envuelve el recurso obtenido por una apertura contabilizada. La reserva se realiza bajo el mismo monitor que el cierre. Un recurso se finaliza a lo sumo una vez. Un intento de cierre con recursos vivos suspende nuevas aperturas y conserva abierto el destructor hasta que se drenen. Un fallo de finalización o del close nativo se conserva como causa de cierre incierto y no permite un segundo intento del destructor. Las operaciones de cada statement siguen bajo los monitores de sus propietarios. Ningún callback puede adquirir gate ni lock de host.

No agregar módulo, dependencia ni API nativa. La primitiva no emite grants ni certifica un driver cualquiera. El paquete siguiente debe usarla como frontera efectiva de cada `prepare` de las conexiones propietarias y temporales y mantener la admisión de cierre bajo el gate existente.

## B4 — Tres rutas exactas y aceptación
Unidad `S4_W05_A3_P1_G1B1_TRACKED_SQLITE_CONNECTION_DEV`.
1. `v5/kernel/contracts/src/main/kotlin/ar/com/faro/v5/kernel/contracts/ConnectionResourceLifetime.kt`
2. `v5/store/reality/src/test/kotlin/ar/com/faro/v5/store/reality/SqliteConnectionResourceLifetimeTest.kt`
3. `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-tracked-sqlite.yml`

Probar cinco conexiones Bundled, cierre bloqueado por un statement nativo, reapertura readonly, prepare rechazado sin reserva, idempotencia, carrera prepare/cierre con timeout y fallo inyectado de finalización o de conexión sin falsear un cierre posterior. Usar descriptores Linux sólo como comprobación experimental. Java21, preflight exacto sobre HEAD^, `:store:reality:test` dirigido y XML original que enumere todos los casos. Las rutas productivas aún no llaman a la primitiva.

## B5 — Disposición
GO limitado a las tres rutas de esta revisión después de guardia documental y READY separado. Se descartan las cinco rutas de la propuesta anterior. NO-GO para transferencia de exclusividad, cierre físico de grafo y G1B global hasta integrar propietarios/probes y certificar hosts. Se mantienen las restricciones operativas de la orden actual.
