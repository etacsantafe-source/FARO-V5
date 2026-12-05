# FARO V5 — A3A1C4J2R · B7 RED_FIX1 · SQLite WAL-aware read sidecars

## B7 — real failure, NO PASS
- Unit `S4_W05_A3A1C4J2R_SQL16_WAL_AWARE_READINESS_DEV`; B6 code `1cc0791680972da0521c4384f4229c6d24894876` exact4. Protocol guard `46258811682` SUCCESS.
- Directed CI `46258811666` FAILURE: compilation succeeded and 5 scoped JUnit tests ran; **4 passed, 1 failed**. Failure `FaroV5Household16WalReadinessTest.c4j2rRealJ1ValidatedCandidateReadOnlyPreservesFiveStoresAndSql15Pointer` at line 87 checks sidecars absent; original XML was uploaded in artifact `15309073432` (no PASS claim). XML exact5 verifier skipped due failed Gradle command.
- Root-cause hypothesis: opening a clean WAL-mode SEALED candidate with normal `SQLITE_OPEN_READONLY`, though never executing SQL writes, creates/readies SQLite `-wal` or `-shm` companions in the original stage. Existing bytes and SQL15 pointer comparisons preceded the failure. Do NOT weaken the assertion or clean genuine live WAL in-place. This is one B7 RED_FIX, not a certified read admission.

## B2 — delta comparison/reuse
- Reuse the already bounded five-store schema validator (`requireStrictV2StoreSchemas` with WAL-aware candidate flag), original C4J1 SQL16 VALIDATED ticket/J1 predecessor, and the Kitchen typed read. No SQL16 ACTIVE mode or policy changes.
- Direct WAL-aware reads on the original sealed stage are rejected for this unit because their SQLite bookkeeping breaks the immutable stage condition. No `immutable=1` workaround (it could hide committed WAL).
- Use a **private temporary diagnostic snapshot** of all five existing SQLite files under the already-held root lease; WAL-aware read probes operate ONLY on that snapshot, never directly on the sealed original. The snapshot is not itself proof that the future selected SQL16 ACTIVE host works; C4J2S must certify genuine pre-switch and selected-host behavior separately.

## B3 — corrected alternative decision
- Do not delete freshly-created source `-wal/-shm` after opening: races/committed frames could be destroyed.
- Do not ignore sidecars in the test or use `immutable=1` on live data.
- Adapt a bounded scratch copy of the **pre-switch SEALED** five-store candidate (NO original WAL sidecars allowed at this stage), with owner/root lock + SQL15 full pointer + J1 ticket/journal validated before and after, and SHA256 source fingerprint equality. Inspect private copy WAL-aware, dispose scratch on normal completion, never ship/activate this as a production SQL16 host.
- If a WAL sidecar already exists on the original candidate, FAIL CLOSED in this RED_FIX (hot candidate requires a separate preaudit and true ACTIVE host). This avoids claiming atomic multi-DB WAL snapshot in a phase that cannot establish it.

## B5 — adversarial acceptance for single RED_FIX
- Preserve all five original tests and the strict no-source-sidecar assertion. The successful test must compare five original database byte arrays, original SQL15 pointer and journal VALIDATED before/after.
- Verify original source is SEALED (no `-wal/-shm/-journal`, NOFOLLOW and hardlink fences) before creating a scratch snapshot; scratch directory private and deletion in finally, with no Apply/migration/stock writes. Deny foreign root lease, revoked owner, ABA, linked sidecars as in original negative tests.
- Re-run exact5 original JUnit XML on corrected SHA and guard. Correct only the Graph read probe and its directed workflow (two exact permitted paths) and preserve other two unchanged. Workflow shall check prior permit `last_code_review.result=RED_FIX` for the two-path correction; previous B7 4/5 remains RED until CI proves exact5.
- A3A1C4J2S, SQL16 ACTIVE/pointer switch/rollback, V2 productiva, pagos, stock real, G15, Auto/Noche OFF. Do not repeat C4J1/C4P or A1/A2.
