# W07-D3B Acreditación local · DEV

## B7
PASS acotado. Código 6d291da2dba0bfb9d9a212b93a75e5ded8835809, CI 47449931942 SUCCESS, guardia 47449931589 SUCCESS, XML original 15902442507. SHA256 ZIP `e16d03dda7be17a043fd1668640d4d4c850950e5d0b3caa176656492e4e2b0eb`; XML `01013a48525eb71722abe5760b5cdb357bcea4ea07bff444d8e2875768538d4e`. 4/4: w07CreditDurableReceiptRecoversWithoutLiveCreditFact, w07CreditEstimateAndCashGrantCannotAuthorizeIncome, w07CreditLossOfEvidenceDuringCommitRollsBack, w07CreditPostsOneLinkedIncomeAndPreservesOriginal.

Ingreso confirmado una sola vez con receipt propio y gasto original intacto. Sin ACL de contado ni ingreso de estimaciones. Pruebas SQLite de rollback y recuperación. Las dos primeras CI no compilaron; se corrigieron los imports y se ejecutaron las pruebas originales en el SHA certificado. Falta retorno D3C y E. Sin productivo.
