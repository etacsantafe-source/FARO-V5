# SmartCompra M4B2A — B7 PASS DEV acotado
Fuente 7fa2bda24e79a274cb9bb841b5abc59d6a054c7c, tree 2b9f2b0fd670c222ec71d544136c6df8291b09df; READY 99a98f82c1396851e54af45f8ab413ee7d749b75, guardia 51297075090 SUCCESS; fuente guardia 51299508158 SUCCESS; WAIT 908fabe01039b359aa5642a1a5907b0ace9a4f01 guardia 51299695785 SUCCESS.
## B7
[CI 51299507971](https://github.com/etacsantafe-source/FARO-V5/actions/runs/51299507971), intento 1, job 158470653254 SUCCESS. ZIP original 17649115284 descargado, CRC íntegro y SHA-256 coincide con catálogo GitHub. SHA exacto dentro del artefacto; XML coincide con manifiesto, 14 tests únicos, cero failures/errors/skipped. 7 pruebas nuevas y 7 regresiones afectadas. Prueba subprocess real antes/después de COMMIT, no reevalúa Apply tras incertidumbre. Compra 5 no incrementa stock; recepción 3 y 2, dos receipts genuinos diferentes, conservación; no duplicados o seed usado como compra aprobada. Root distinto, pin/ABA y exclusión interproceso, no mezcla de owner, ledger superior no soportado rechazado, stock/finanzas sintéticos intactos fuera del scope. Prueba JVM, no Android ni G15. No declarar M4B2B ni Undo PASS. Evidencia:
```
['smart-evidence/gradle.log', 'smart-evidence/xml-sha256.txt', 'smart-evidence/source-sha.txt', 'v5/maintenance/build/test-results/test/TEST-ar.com.faro.v5.maintenance.Sql16DevOwnerOperationPhaseBindingT2Test.xml']
smartT04RejectMissingExcessWrongUnitStaleAndForeign()
smartT04SeededPurchaseWithoutCanonicalReceiptCannotAuthorizeReception()
smartT01T02T03PurchasePartialReceiveAndUniqueRealReceipts()
productExactIncomeRecoversOriginalCommit()
a3SessionReadsKitchenWhileSameRootLockExcludesOtherProcess()
a3SessionClosesNativePartialOpenBeforeOwnerReleases()
productExactIncomeRevocationRollsBackBeforeCommit()
w06WitnessUsesThePinnedRealityOfTheAuthenticFiveStoreRoot()
smartT05RevocationAtFinalCommitRollsBackAndNeverReplays()
smartT08RejectUnsupportedConsumptionHistory()
w06FinalGateRejectsReentrantHouseholdRevocation()
smartT06CrashBeforeAndAfterCommitReconcilesOnlyOriginalReceipt()
a3RecipeSaveCommitsCreateEditAndRetriesSameReceiptWithoutSideEffects()
smartT07ForeignRootAndWrongPinCannotMount()
XML 9b949aec27e5dcfb1b6af0aa9b8ee741ad1cf7d7da6e9279628d972fbfc4c6fc ZIP 6289110e04cabf6a54c53a4f8888b65fb0499395d83d16f8129f1a4cb0421cc8 14/14 PASS
```
B7 PASS sólo M4B2A backend aislado. Permiso BLOCKED, writer previsto RELEASED 4609. Sigue M4B2B exact11 NO READY, con guardia y autorización individuales.