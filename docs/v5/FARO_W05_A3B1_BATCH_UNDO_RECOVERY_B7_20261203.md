# A3B1 · Corte real y Undo total del lote; cierre DEV

## B7 — PASS 3/3 con XML original

Unidad S4_W05_A3_A3B1_KITCHEN_BATCH_UNDO_RECOVERY_DEV. Código `01d3b2a3f5e52e027f470256bf67094256c2ee82`, CI 47224965226 SUCCESS job 144676737769, guard 47224966328 SUCCESS. Artefacto 15784081019 del mismo SHA, ZIP `b83bd8af4005f55a8baf50f16ff054be84a8354ace54d75fd7424917c4f63c36`, XML `ea98b3d5b605a3fd83f8d4f4b484d25d7d7e950955f141e61c6b6279f8f57b5c`. Tres tests, 0 fallos, 0 errores, 0 omitidos.

- a3KitchenUndoRequiresIndependentGrantAndAuthenticCurrentOrigin PASS
- a3KitchenBatchCrashBeforeCommitLeavesNoPartialConsumptionAndCannotReplayUnknown PASS
- a3KitchenBatchCrashAfterCommitReconcilesAndUndoReturnsBothLotsInOneReceipt PASS

Se detuvo una JVM real después de la primera fila SQL, antes de COMMIT: 0 consumos, 0 recibos batch y estado incierto sin reejecutar. En otra JVM, se detuvo después del COMMIT y antes de grabar Workspace: se recuperó el mismo receipt con dos consumos. Undo autorizado independientemente devolvió exactamente ambos lotes con un solo receipt nuevo, sin repetición ni Outbox y originales intactos. El B7 de batch 47223905804 demostró además faltante, cancelación/revisión, confirmación y atomicidad. A3B1 cerrado exclusivamente en copia Linux SQL16 DEV; no hay stock real, APK, API35 ni Moto G15 certificados por estos jobs. Siguiente A3C0: preparados y sobrantes medidos.
