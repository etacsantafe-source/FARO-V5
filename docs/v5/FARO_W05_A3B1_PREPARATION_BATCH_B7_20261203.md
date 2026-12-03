# A3B1 · Confirmación atómica de preparación SQL16 DEV

## B7 — PASS 3/3 con XML original

Unidad S4_W05_A3_A3B1_KITCHEN_ATOMIC_PREPARE_DEV. Código `54eef5e8a6607f8ea76d5fec27e7cdbf3a6399ab`, CI 47223905804 SUCCESS job 144673021271, guard 47223905777 SUCCESS. Artefacto original 15781244922 del mismo SHA, ZIP `18d07c13455b32affb0034593635500b5cc7e74fc7d55852716ed41f3bc9f29a`, XML `f5740fdf8175f7f603556a31da2f2cf01daae0e6de2f9c5415ea1a9aac513781`. Tres tests, 0 fallos, 0 errores, 0 omitidos.

- a3KitchenBatchCommitsBothLotsWithOnePreparationReceipt PASS
- a3KitchenBatchRejectsShortLotAndRollsBackFirstNativeInsertOnFailure PASS
- a3KitchenBatchDeniesPreviouslyApprovedMenuAfterCancellation PASS

Dos lotes y dos ingredientes se consumen dentro de una única Reality, con un PREPARED de Cocina enlazado y un único receipt COMMITTED. Reintento idéntico devuelve el mismo receipt. Se comprobó que el rechazo de disponibilidad y de menú cancelado no genera consumos, y un fallo después de la primera inserción SQL nativa revierte todas las filas. El stock es fixture DEV; originales/no Outbox verificados, no mutación productiva. A3B1 sigue abierto hasta Undo grupal y corte de JVM de la propia preparación antes y después de COMMIT.
