# W06/W07 H3 regresión diferencial · DEV

## B7
PASS acotado. Código 217c13d79a03bf449fa4e320fd631380e54bcc07, CI 47466597629 SUCCESS, guardia 47466597768 SUCCESS, artefacto XML original 15908863680. ZIP SHA-256 `0480fa0a95209f47f8a1c87cb067f32e4ea26112255080bdaceb5df9518bed76`. 10/10, cero fallos/errores/skips.
- TEST-ar.com.faro.v5.maintenance.Sql16DevOwnerOperationPhaseBindingT2Test.xml SHA-256 `e77752a08ffbaa8f456e73f815000590db63a1217f9f37b6cc8bdb52acbc8d40`: w06HostReviewCannotIssueFinancePolicyOrApplyWithoutIt, w06CrashAfterCommitReconcilesWithoutOwnerGrantsOrCurrentClock, w06MatrixFirstOwnerConflictLeavesNoFinanceMutationOrReceipt, w06CrashRecoveryRejectsAChangedDurableSealWithoutApplyingAgain, w06FinalGateExcludesCompetingFinanceProcess, w06MatrixLateFinanceOwnerRevocationRollsBackBothAndReceipt
- TEST-ar.com.faro.v5.generation.FaroV5Household16V13StagedReplayTest.xml SHA-256 `9691654e841fc12c56b2a7e91a1120c08397ce5097b6cb203aa8e3088ba916e4`: w06UndoFullStageReconcilesAndReversesBothOwners
- TEST-ar.com.faro.v5.store.reality.RealityW06Sql16AtomicCoreTest.xml SHA-256 `0d44f53ba0d348235e2f120ff3c8d2a142713371b96a4e6265a4f056a6802186`: w06UndoWorkspaceObservesOneExactDurableReceipt, w06UndoOriginRejectsUnconfirmedOrAlteredSourceIdentity, w06UndoTxnFinalExpiryRollsBackEvenProvisionalReceipt

10 casos dirigidos, sin repetir la matriz histórica. Se comprobaron dos authorities, revocación y rollback, otro proceso, recuperación y sello, Undo W06 histórico y restauración FBS2. No código runtime nuevo para H3 ni cambios administrativos H4.
