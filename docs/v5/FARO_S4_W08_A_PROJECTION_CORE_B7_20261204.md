# W08-A Motor de proyección · DEV

## B7
PASS acotado. Código 65be92947aa74bc78773a7c35dacaa52d077127a, CI 47466041482 SUCCESS, guardia 47466041180 SUCCESS, artefacto XML original 15909172053. ZIP SHA-256 `03bf84317225b511af876638722b39f67343ee191ede85f6f40050c735806041`. 9/9, cero fallos/errores/skips.
- TEST-ar.com.faro.v5.owner.finance.api.W08BalanceProjectionTest.xml SHA-256 `44d641e696ccbcb37c6af8060de366ec472870423445a5504727f671d7463d0e`: changedOrDuplicatePaymentIdentityMakesAffectedFutureUnknown, exactLedgerCutoffAndOverflowAreOrderIndependent, unknownHistoryIsNotZeroButConfirmedOpeningZeroIs, currenciesStaySeparateAndUnscopedCommitmentsDoNotBecomeAccountDebts, absentAndRevokedInputsFailClosedAndEstimatesNeverBecomeCash, movingDetailKeepsLongOccurrencesAndDoesNotChangeChart, paidLinksAndPartialsCountOnlyOutstandingWithoutDoubleCounting, axisSplitsBothZeroCrossingsAndNeverBridgesAGap, twelveCivilMonthsSeparateCutoffAndEstimatedClose

Proyección civil con saldo real y cierre condicionado separados, por moneda, sin truncar compromisos. Huecos, revocación y aritmética exacta. Segmentos bajo cero sin interpolar datos faltantes. No escribe Reality. Los RED_FIX corrigieron constantes y el orden de timestamp/revisión de la fixture, sin modificar el motor. Owner, Android y E pendientes.
