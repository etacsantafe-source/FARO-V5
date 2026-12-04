# W06-3E3A · Custodia física de la etapa DEV de Undo

## B7
PASS ACOTADO 4/4, cero errores, fallos u omitidos. Código `a018c933e6d7409f6118885d0bbe3f6d6f21efa3`; [guardia 47421182228](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47421182228) SUCCESS y [CI 47421182318](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47421182318) SUCCESS. Preauditoría 47420756487 y READY/preflight exact3 47420979511 SUCCESS. [XML original](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47421182318/artifacts/15888795157) autenticado por SHA de código, ZIP `eac7a93d2611e3b847ead43621be4a2c4d0de720c06c0f04c0aa0f59f210adec` y XML `4cc8b0c509d4172e3c4f84af9bd23d5734c1b938a38f4a39d376f53d33a162c2`.

- Testigo nuevo de etapa inactiva validado sólo mientras existe el mismo préstamo de FileDevRootLease. Exige árbol canónico, digest esperado y cinco inodos distintos; ninguna escritura en los cinco archivos.
- Rechaza puntero completo o digest ajenos, gate prestado de otro dueño, otro hilo, testigo escapado y hardlinks. Reemplazo idéntico en bytes se rechaza; restaurar el pathname no revive el mismo testigo.
- Las pruebas ejercitan FileLock y archivos de fixture; no abren SQLite ni prueban procedencia lógica de una copia. La garantía sólo cubre escritores cooperantes. No concede grants ni activa v17, SQL16, stock ni pagos; no Android, FBS2v17 ni T17.

Sigue diferencial W06-3E3B, no READY aún: docs/v5/FARO_S4_W06_3E3B_ATOMIC_UNDO_TRANSACTION_B1_B5_20261204.md. W06 y W07 continúan sin activar.
