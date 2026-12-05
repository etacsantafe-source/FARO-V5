# W10P1 — exact synthetic Finance limit Review and receipt

## B1
W10D/H certify synthetic read/chart, not Apply. Existing W01 reviewed Finance binding and canonical FinanceBudgetChangePayload implement SET and CLEAR on ACTIVE9; SQL16 selected DEV forbids that legacy entrypoint. Reality finance_budget_limit is a declared limit, not evidence of spending or a balance. RealityFinance9Budget.change updates the canonical limit row and finance_state.revision in the same supplied SQLite transaction without writing finance_entry, finance_transfer, commitments, or an outbox. W10N3 proof supersedes no W01 or W09 evidence.

## B2
No V4.4 import, duplicate ledger, fixture-issued authority or manufactured receipt. Reuse canonical SET binding and built-in contract, Workspace selected-chat Review and AtomicApply journal/receipt, and pinned custody for the second synthetic root only. Use a bounded exact read of limit/revision, not actual or estimated spending. Finance remains its only owner.

## B3
Reject transfer/entry/settlement as an integration probe, permission reuse from W06, global ACTIVE9 enablement, generic Finance writes, and exposing the command in another route. Choose one standalone mutually exclusive typed profile for one fixed synthetic budget SET (no CLEAR, no reverting/budget Undo, no overwrite) guarded by live owner/root/pin/epoch, stale-revision denial and the exact approved plan.

## B4
Exact paths after separate READY:
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityFinance9Budget.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/Sql16DevFinanceBudgetAdmission.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevFinanceBudgetHost.kt
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- .github/workflows/faro-v5-w10p1-finance-budget-synthetic.yml
Bind only the current canonical Finance SET to one independent fixed DEV key (2100-01, W10-SYNTHETIC, ARS) and limit 12345 minor units. Reserve and promote only the one exact Workspace-canonical plan, fence actual mutation, receipt and COMMIT to its active scope and authoritative command, and preserve true rollback/quarantine. No replacement budget once committed. Receipt-only read gets no writable Reality profile. Use fresh explicit reconciliation consent only to acknowledge the already-COMMITTED canonical receipt; verify same original receipt, no duplicate apply. No change to the certified W09 copy; no production/Internet/output. This backend gate is separate from ordinary Android UI and subsequent W10 global DEV verification; no W11.

## B5
Conditional GO after differential check against current HEAD, guard, independent READY/preflight. Original JVM tests: no budget before approval/application; reject unauthorized/foreign/revoked/non-exact plan, wrong roots, and stale scope; single genuine limit + COMMITTED receipt with idempotent retry; post-COMMIT interruption requires fresh acknowledgement (not Apply), durable after reopen. Raw SQLite snapshot diff of Finance money tables, stock, Planning and outbox must remain unchanged, and immutable W09 read-only sample is not accessed. Android UI and affected owner regressions assessed for final evidence. Do not certify unavailable evidence.
