# FARO V5 · W05-A3 P1 G1B1 · Lease común para observaciones SQL16 DEV

Unidad `S4_W05_A3_P1_G1B1_SQL16_OBSERVER_ROOT_LEASE_DEV`. Baseline funcional `0386dfb593593a620ca69560a9c9b9bdbd333003`; B7 previo: `docs/v5/FARO_S4_W05_A3_P1_G1B1_SQL16_OWNED_BORROWED_B7_PASS_20261202.md`.

## B1 — Delta verificado
`v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt` blob `882abeb39bc68534d05e330ade891aeb587e0c10`, 830–934: `acquireExistingReadTreeDevOnly` verifica estructura mediante SecureDirectoryStream, requiere lock existente y abre sin CREATE. El entrypoint normal conserva modo con creación de lock. Ambos abren un canal propio, fuera del registro local introducido para C4J1/INTENT. El observador mantiene quiescence de escritura en sus métodos y no entrega el lease ni una autorización de snapshot. Los workflows antiguos que listan esta ruta ya se condicionan por FARO-UNIT.

## B2 — Reutilización
Reusar el lease físico y la exclusión local de `S4_W05_A3_P1_G1B1_SQL16_OWNED_BORROWED_ROOT_DEV`, las verificaciones de root y lock existentes y el contenido inerte de las observaciones. Mantener pruebas y contratos D2A y D2B0B3A. El contrato de V4.4 es de otro alcance y no aporta el modo existente de Maintenance.

## B3 — Alternativa
Usar la misma implementación física con un modo interno para abrir el lock existente sin CREATE. Mantener las comprobaciones de árbol anclado en el observador, con identidad de raíz estable a ambos lados de la adquisición. Descartar reutilizar el modo que crea lock, agregar otro canal de inspección o convertir datos de observación en un permiso.

## B4 — Rutas exactas
1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileDevRootLease.kt`
2. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt`
3. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16ExistingOwnerReadTreeT2Test.kt`
4. `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-sql16-observer-root.yml`

- Agregar un modo de adquisición existing-only dentro de maintenance. Usar el registro de ocupación compartido en ambos modos. No abrir ni crear el archivo si falta en existing-only.
- Mantener el observador sin acceso a puntero mutante ni a modo prestado. Validar el árbol estructural antes y, con el mismo rootKey, después de adquirir, sin reemplazar las pruebas por pathname del contenido de los records. Conservar revocación persistente en el observador, cierre idempotente y la interfaz anterior.
- CI dirigida a suites de identidad D2A (5), existing tree (9 más un caso de exclusión entre el lease físico y observador con gates distintos) y binding de fase (84). No recontar los certificados previos como nueva funcionalidad. Verificar originales con lote total esperado 99.

## B5 — GO acotado
Migración aislada del observador, condicionada a B7 PASS original de C4J1/INTENT, guardia de este documento y READY exacto separado. El observador ya opera bajo quiescence y no entra a la adquisición desde un gate de lectura. G1B1 global y P1 siguen abiertos por exclusión transversal y cierre del grafo. SQL16 ACTIVE, V2 productiva, pagos, Apply, stock real y Auto/Noche OFF. Sin acceso SQL de snapshot ni cambios de pointer.

## Próximo delta P1, verificado en el mismo árbol
- `FaroV5GenerationStoreGraph.kt` blob `576f731a3bf3dbd0c84f1c9a147382be6556fb53`, 85–91: el cierre intenta Workspace, Aux, Evidence Web, Evidence Comercial y Reality, pero descarta el resultado de cada cierre. No se puede transferir la raíz a Maintenance basándose sólo en que este método retornó. RealityStore puede rechazar close con transacción activa. Definir cierre comprobable que intente todos los handles, conserve el primer fallo y los fallos suprimidos y mantenga la reserva/lease hasta cerrar correctamente. Conservar el comportamiento de callers históricos donde no se está introduciendo esa promesa.
- `FaroV5Planning8DevCutoverOwner.kt` blob `c9d3012186b2d28ed5dbddd81e065404fe9ae57b`, 158/172/222 abre graph desde callbacks de activación y rollback. En el flavor Android DEV lo invoca `FaroV5V2Planning8DevHost.kt` desde CoreDev. La ruta ya entra bajo la sesión CoreDev, por lo que migrarla al selector con préstamo y no con otra adquisición. Los callers que no traigan lease deben adquirir antes de las lecturas de journals o la creación de stores, según su contrato.
- El observador Maintenance tiene un modo `acquireExistingReadTreeDevOnly` sin CREATE ni mkdir. Al incorporarlo al lease común, exigir modo existing-only y pruebas de ausencia de efectos; no sustituirlo por el modo que crea en C4J1/ledger. Aislar el permiso de cierre del grafo de cualquier autorización PRE/POST o SQLite.
- Para G2/G3 una época válida tiene que cubrir el lease vivo, la quiescence, y un estado documentado de los cinco handles, incluidos los checkpoints. Registrar un WAL presente con su DB correspondiente y la presencia/metadatos de SHM por separado. SQLite trata el WAL como estado persistente y el SHM como índice de coordinación. Abrir la copia en destino privado, preservar bytes originales de evidencia y validar las seis secciones allí. Vínculos directos `https://www.sqlite.org/wal.html` y `https://www.sqlite.org/walformat.html`.
- P3–P6 quedan encadenados por A3A1C → A3A2 → A3B0 → A3B1 → A3C0 → A3C1 → A3D. Se verificaron los seis B1–B5 existentes y su dependencia inicial A3A1C B7 para Review/Apply de recetas/menús. Mantener el planificador read-only sujeto al CRUD y al owner real, y conservar el requerimiento de transacción multiingrediente antes de preparados.
- Las aperturas y algunos fences Household12–15 funcionan dentro de `gate.withMaterialWrite` (lado lectura del ReentrantReadWriteLock). No migrarlas llamando allí a `FileDevRootLease.acquire` o `requireLive`, que hoy toman el lado escritura: el gate no admite ascenso de lectura a escritura. Reubicar la adquisición antes del gate o usar una frontera de admisión exclusiva. Para fences por operación verificar liveness con bloqueo propio del lease y una prueba de orden, sin ascender el gate. Esta restricción alcanza el lote de hosts vivos y no al observador Maintenance, que ya entra por quiescence.

