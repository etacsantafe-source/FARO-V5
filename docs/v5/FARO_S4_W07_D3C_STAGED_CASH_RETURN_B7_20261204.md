# W07-D3C Devolución íntegra en copia · DEV

## B7
PASS acotado. Código 6a4178d5e58fdd96e569a3d9dc99aeef15cec905, CI 47452954639 SUCCESS, guardia 47452954774 SUCCESS, XML original 15903780715. SHA256 ZIP `bdb1ca1091650e787bc305f60108efb505a0edea8a3a064414927944d255c39b`; XML `b2b42e31c520007fdcbc71494432ccebeeb2c523ff174cdefff38d1e3e481339`. 5/5: w07ReturnCommitsBothOwnersAndObservesReceipt, w07ReturnFactRevokedBeforeCommitRollsBackBoth, w07ReturnMissingProofCannotUseLegacyUndo, w07ReturnRegressionW06AppliesWithoutW07Claim, w07ReturnRejectsExistingLinkedCredit.

Tras corregir compatibilidad de dos constructores W06, dos ledgers de compensación y un recibo Undo sobre copia v17 auténtica SQLite, sin cambiar origen. Exige devolución íntegra confirmada y no acreditada previamente; se probó rollback tardío, recuperación del recibo y regresión W06. Falta aceptación global de la cadena y prueba FBS2 integrada W07.
