# W06-3E3B · Núcleo transaccional de Undo sobre etapa inactiva DEV

## B7
PASS ACOTADO 4/4, cero fallos, errores u omitidos. B6 `7e81f92487674f778b0cb8e94cadc829d3849fd9`; [guardia 47422124095](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47422124095) SUCCESS, [CI 47422124130](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47422124130) SUCCESS, READY/guard/preflight exact4 47421908714 SUCCESS. Los cuatro blobs coinciden con las rutas autorizadas. [ZIP de XML original](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47422124130/artifacts/15889416441) SHA-256 `574b603fc196c253e373b7b4b96d7aa6778fc29e0c771ff38c45ac6a7fa1bc81`, XML `c0359eb854949f544c1084ea447013e2304511231b915ce15defdd20302ee7f9`, ligados al SHA exacto.

- El fixture parte de un COMMIT W06 genuino. Custodia FileLock de cinco rutas, SQLite WAL/FULL v17 en la copia, un PREPARED durable por intención de negocio y un COMMIT de la pareja, con recibo único enlazado al original.
- Denegación Finance tras la inserción Household: rollback total de las dos reversas y del recibo; el PREPARED se conserva. Expiración inmediatamente antes de COMMIT: también revierte el receipt provisional y ambas filas.
- Reabrir frente a COMMITTED o PREPARED devuelve RecoveryRequired sin repetir nodos ni emitir recibo. Original intacto en bytes, sin nuevos grants, stock, outbox ni ingresos ficticios.
- Prueba del núcleo con dos puertos de autoridad provistos por el fixture, sin host ni autenticación al usuario. La autorización operativa de owners/Workspace, pruebas de crash de Undo, conciliación exacta y aceptación de T17 no se dan por satisfechas. Sin Android ni producción, W07 BLOCKED.

Siguiente delta W06-3E3C: docs/v5/FARO_S4_W06_3E3C_UNDO_WORKSPACE_RECOVERY_B1_B5_20261204.md; necesita guardia y READY exacto propio.
