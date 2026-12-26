# FARO V5 — R3-C4B RED_FIX acknowledgement boundary exact2

## B1
Directed CI52016393445 source e9565e9b81b09cdb72acd6582b2d518b9aa26569: Linux 56/56 original ZIP17938912946 SHA256 7e1e91f13c7b7daf5825663a8a97fbd4c904dd81577039a72674cdb8f9c64eaf. Android 17/18, G07 sole failure (OverlappingFileLockException during native receipt count after fault) original ZIP17940941794 SHA256 b41f8e7aa1947ed19790f50148a8625ca0ae2861a8901a1340e66842d0b96a17; original XML SHA256 87fd8c411c65bf35f7faf0963643ca807789b79aeceb01467008a9466013dc8f. Preserve red originals. Guard52016393186 and WAIT52016483986 SUCCESS. G01–G06,G08–G10 and eight C4A/C3/C2 regressions passed.

## B2
G07 fault AFTER_REALITY_COMMIT was injected inside ProductChatCommitFence callback, immediately following SQLite COMMIT, while RealityStore still owns its transaction scope. RealityStore.run catches the injected exception and attempts ROLLBACK; SQLite has already committed, rollback cannot be verified, so existing required quarantine retains FileDevRootLease. Native receipt count then throws OverlappingFileLockException. Do not disable quarantine, force lease, treat actual ambiguous SQLite failure as safe, or fabricate a receipt. The intended lost-ack edge is AFTER successful RealityStore/ApplyTransactionExecutor completion and BEFORE canonical Workspace ObserveCommitted, as already implemented by Sql16DevProductFinanceAccountHost.afterCommit and ReviewedConversationApplyCoordinator. Move test seam out of COMMIT callback to this exact acknowledgement boundary. Before injecting, independently match actual committed attempt and receipt emitted from canonical Reality; then throw before Workspace transition, preserve UNKNOWN and actual journal/receipt, verified close and fresh read-only reconciliation. No changes to physical witness, schema, grant checks, owner/account/receipt data, or SQLite rollback/quarantine.

## B3
Reuse existing ReviewedConversationApplyCoordinator committed path and trusted Workspace.advance ObserveCommitted interception. A real ambiguous SQLite COMMIT failure still quarantines correctly; this correction tests a lost acknowledgement rather than a storage close/rollback failure.

## B4
Exact subset of approved original exact11, 2 paths:
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/BetaGenesisFinanceAccountDev.kt
- .github/workflows/faro-v5-beta-r3c4b-finance-account-directed.yml
Keep original G07 test unchanged; rerun G04/G05/G06/G07/G08 to cover healthy commit, replay, revocation, lost ack, PREPARED unknown. Other 13 Android original cases (including actual lease/phase/legacy C4A/C3/C2) and all 56 Linux original retain evidence only if every other blob unchanged; directed corrected Android compiles new source. Workflow exact2 RED_FIX marker only, full original matrix remains available in original CI. No broad re-run and no changes to unrelated history.

## B5
Same human-authorized exact11 candidate; scope narrowed, no new approval. Separate D0 guard SUCCESS, separate READY exact2, preflight, writer CAS. STOP after repeated same-cause failure. Preserve original red logs/XML. No production/real data/stock/funds/G15/Auto/Noche.

## B7
RED_FIX REQUIRED; not PASS. Original Android 17/18 including actual G04 first account commit, G06 both revocations and G08 unknown; G07 fails post-commit test seam due to correct rollback uncertainty quarantine. Must obtain corrected original Android XML and verify unaffected original evidence before scoped B7.
