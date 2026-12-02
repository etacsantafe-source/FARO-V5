# FARO V5 · P1 G1B1 SQL16 DEV · B7 RED_FIX
Unidad `S4_W05_A3_P1_G1B1_SQL16_OWNED_BORROWED_ROOT_DEV`. Código `e9b2ce4f9db1e495dc27238bea128ee4ed64c9ba`, guardia 46811333088 SUCCESS. CI 46811333184 FAILURE.

## B7 — Resultado original
Artefacto 15572180327, ZIP SHA-256 `d90f001d032ea6bd10565f51c3635a0acc760119df4666c6662efc4857170449`. Se verificaron cinco XML originales: PRE 16/16, POST 16/16, ticket 7/8, INTENT 8/8 y lectura física 8/8. Total 55/56. El caso `c4j1TicketTamperingAndConcurrentRootLeaseCannotAuthorize` espera `OverlappingFileLockException` al adquirir C4J1 cuando ya está ocupado por su JVM. El nuevo registro devuelve `IllegalStateException` en ese caso. El rechazo de la adquisición funciona; la excepción pública prevista cambió. No certificar PASS ni cambiar el test histórico.

## B1 — Delta
La línea de reserva local en FileDevRootLease modela correctamente la colisión dentro de la JVM, pero debe emitir la misma excepción que `FileChannel.tryLock` emitía para C4J1. La contención interproceso (`tryLock` nulo) es otro resultado. El ledger envolvía históricamente la colisión local como `IllegalStateException`.

## B2 — Contrato que se conserva
Mantener el registro local, la exclusión entre C4J1 y ledger, el cierre antes de entregar autoridad, y las cinco suites definidas en el B1–B5 base `docs/v5/FARO_S4_W05_A3_P1_G1B1_SQL16_OWNED_BORROWED_LEASE_B1_B5_20261202.md`. V4.4 carece de contrato de lease comparable. Reusar los dos mecanismos de rechazo y la misma CI.

## B3 — Alternativa seleccionada
Emitir el tipo estándar `OverlappingFileLockException` desde el registro local al detectar ocupación y propagar la misma excepción si la reporta el lock nativo. Envolverla únicamente en la frontera del ledger, con el mismo tipo, mensaje y causa históricos. Descartar volver a abrir el canal sólo para obtener el tipo histórico o modificar las expectativas legítimas del test.

## B4 — Exact2
1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileDevRootLease.kt` — rechazo local con el tipo de excepción Java esperado por C4J1, conservar colisión interproceso como hasta ahora.
2. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16WalIntentLedger.kt` — adaptar sólo la excepción de solapamiento a la API legacy del ledger.

## B5 — GO RED_FIX acotado
Sujeto a guardia de esta revisión y READY separado. Verificar los 56 casos en XML originales del nuevo SHA. Los nuevos negativos PRE siguen vigentes. SQL16 ACTIVE, V2 productiva, stock real, pagos y Auto/Noche OFF. P1 global todavía abierto.

## Próximo delta P1, verificado en el mismo árbol
- `FaroV5GenerationStoreGraph.kt` blob `576f731a3bf3dbd0c84f1c9a147382be6556fb53`, 85–91: el cierre intenta Workspace, Aux, Evidence Web, Evidence Comercial y Reality, pero descarta el resultado de cada cierre. No se puede transferir la raíz a Maintenance basándose sólo en que este método retornó. RealityStore puede rechazar close con transacción activa. Definir cierre comprobable que intente todos los handles, conserve el primer fallo y los fallos suprimidos y mantenga la reserva/lease hasta cerrar correctamente. Conservar el comportamiento de callers históricos donde no se está introduciendo esa promesa.
- `FaroV5Planning8DevCutoverOwner.kt` blob `c9d3012186b2d28ed5dbddd81e065404fe9ae57b`, 158/172/222 abre graph desde callbacks de activación y rollback. En el flavor Android DEV lo invoca `FaroV5V2Planning8DevHost.kt` desde CoreDev. La ruta ya entra bajo la sesión CoreDev, por lo que migrarla al selector con préstamo y no con otra adquisición. Los callers que no traigan lease deben adquirir antes de las lecturas de journals o la creación de stores, según su contrato.
- El observador Maintenance tiene un modo `acquireExistingReadTreeDevOnly` sin CREATE ni mkdir. Al incorporarlo al lease común, exigir modo existing-only y pruebas de ausencia de efectos; no sustituirlo por el modo que crea en C4J1/ledger. Aislar el permiso de cierre del grafo de cualquier autorización PRE/POST o SQLite.
- Para G2/G3 una época válida tiene que cubrir el lease vivo, la quiescence, y un estado documentado de los cinco handles, incluidos los checkpoints. Registrar un WAL presente con su DB correspondiente y la presencia/metadatos de SHM por separado. SQLite trata el WAL como estado persistente y el SHM como índice de coordinación. Abrir la copia en destino privado, preservar bytes originales de evidencia y validar las seis secciones allí. Vínculos directos `https://www.sqlite.org/wal.html` y `https://www.sqlite.org/walformat.html`.
- P3–P6 quedan encadenados por A3A1C → A3A2 → A3B0 → A3B1 → A3C0 → A3C1 → A3D. Se verificaron los seis B1–B5 existentes y su dependencia inicial A3A1C B7 para Review/Apply de recetas/menús. Mantener el planificador read-only sujeto al CRUD y al owner real, y conservar el requerimiento de transacción multiingrediente antes de preparados.

