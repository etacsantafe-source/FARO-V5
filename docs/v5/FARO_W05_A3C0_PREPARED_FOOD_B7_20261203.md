# A3C0 · Preparados y sobrantes medidos, backend SQL16 DEV

## B7 — PASS 3/3 con XML original

Unidad S4_W05_A3_A3C0_PREPARED_FOOD_SQL16_DEV. Código `fd5601f624cd36bc7d47215d31cb20ff37f69224`, CI 47226259932 SUCCESS, job 144681250379, guard 47226259992 SUCCESS. Artefacto original 15785055254 del SHA exacto, ZIP `f045d12f09138c18386b72d4945e27906cb46506c46078d121e690f115d01213`, XML `cb534ad5f1c4dee2bb409ad58e7d230a43fdac4650468c7da3769b603006dbb9`. Verificación independiente: tres tests 0 fallos/errores/omitidos.

- a3KitchenBatchCommitsBothLotsWithOnePreparationReceipt PASS
- a3PreparedFoodUndoMeasurementErasesAvailableLotNotHistoricalEvents PASS
- a3PreparedFoodMeasuresExplicitlyAndUseUndoStayOutOfIngredientLedger PASS

Medición explícita con consentimiento propio ligado a preparación COMMITTED y a su recibo; cantidad/medida/revisión, uso limitado al saldo del lote y Undo de uso o medición con recibo exacto. Las previsiones no generan existencias. Antes/después, mismo ledger de ingredientes y Outbox vacío; originales intactos. A3C0 cerrado sólo en backend SQL16 DEV. Próximo: A3C1 Android real API35 y fuente 200%; no se instaló ni verificó Moto G15.
