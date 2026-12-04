# W06-3E4A · Grants Household y Finance independientes
## B7
PASS ACOTADO 4/4, cero errores, fallos u omitidos. B6 `c0ea65f49dd107afc7fb6faea00423f61b3bb042`; [guardia 47425190430](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47425190430) SUCCESS, [CI 47425190629](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47425190629) SUCCESS, READY/preflight exact4 47424978640 SUCCESS. Cuatro blobs exactos verificados. [XML original](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47425190629/artifacts/15890118546), ZIP SHA-256 `3c0154370ffd16565d6a7bcbf4921c0294d9310e147d29dc90f2b48cd474b5b3`, único XML SHA-256 `9e5acd304a79d10e5e34d913a282f4d9ffbc9dcdae72b6ca238df3d23a0dbe02`, vinculados al SHA exacto.

Las capacidades de Household y Finance se emiten por separado, con identidades/tipos y epoch propios, hechos exactos, misma intención/receipt, fingerprint y full pointer de la copia. Una Review no crea grants; se reclaman juntos una sola vez dentro del mismo préstamo, no se restauran ni rehacen en Recovery. El núcleo verifica identidad de ambos scopes después de callbacks y antes de SQL COMMIT.
- Review sola y Finance sin emitir no sirven; dos permisos actuales producen un solo receipt en SQLite real y no autorizan otro Apply.
- Revocar Finance después de Household o Household inmediatamente antes del COMMIT revierte ambos efectos y el receipt; quedan sólo el origen y el PREPARED previsto.
- Scope ajeno, epoch reemplazado y préstamo escapado son rechazados sin nuevo PREPARED. Sin efectos en stock, pagos o selección.

Los emisores de prueba representan los owners DEV. Todavía falta conectarlos al host de la copia autenticada, proyecciones y aceptación T17/global. Producción OFF, W07 BLOCKED. Próximo diferencial: docs/v5/FARO_S4_W06_3E4B_AUTHENTICATED_UNDO_STAGE_B1_B5_20261204.md.
