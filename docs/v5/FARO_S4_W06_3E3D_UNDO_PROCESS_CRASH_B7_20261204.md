# W06-3E3D · Caídas JVM y exclusión de proceso de Undo DEV
## B7
PASS ACOTADO 3/3, cero errores, fallos u omitidos. B6 `ca3e501148a460088ecc8cff1034f5cdcc0e2936`; [guardia 47424088583](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47424088583) SUCCESS, [CI 47424088731](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47424088731) SUCCESS, READY/preflight exact6 y guardia 47423893781 SUCCESS. Seis blobs exactos verificados. [XML original](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47424088731/artifacts/15890084549), ZIP SHA-256 `858acb527aadfaa681abee0df3597cb857f8e40e4b5dd853c84b37983d1f5b8c`, único XML SHA-256 `a2ed0f6bbb44440205b7d8b02831bea02dd478f8dd0c70655dc1eba30c79718a`, vinculados al SHA exacto.

- JVM hija (PID distinto) hizo halt 78 antes de COMMIT con dos reversas/receipt provisionales, manteniendo conexión abierta. Al reabrir sólo PREPARED/UNKNOWN y ningún efecto de Undo ni receipt nuevo.
- Halt 79 después de COMMIT, antes de cerrar Reality u observar en Workspace. WAL presente; al reabrir, ambas reversas y el mismo recibo reconciliados, sin replay/grants. Bytes de la fuente intactos.
- JVM competidora rechazada explícitamente por el FileLock en la ventana final, luego adquirió sólo tras cierre del dueño. Sigue un solo receipt de Undo; sin nuevas mutaciones.
- Apertura v17 exige archivo existente sin CREATE y con NOFOLLOW. Exclusión cooperativa DEV Linux/JDK21; no sustituye verificación física Android ni establece autoridad a partir de una Review. T17 y matriz global aún no cerrados; W07 BLOCKED.

Siguiente delta: docs/v5/FARO_S4_W06_3E4A_UNDO_OWNER_GRANTS_B1_B5_20261204.md; necesita guardia y READY independiente.
