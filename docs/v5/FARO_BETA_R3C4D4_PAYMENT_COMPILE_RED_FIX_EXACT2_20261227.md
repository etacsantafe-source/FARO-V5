# FARO R3-C4D4 · RED_FIX compilation exact2

## B7
Source 4eacd1b4f26f1c9ac7d6971a63b3e438a61cc244 (guard 52060383638 SUCCESS), WAIT_CI 51c9090203d0a74545addbdb40e6c8e15595f9ab writer RELEASED 5356. Directed CI 52060383644 Linux job 160971806602 failed before Reality tests: Kotlin REDECLARATION conflicting local val commitment, Sql16DevFinanceCommitmentAdmission? and Sql16DevFinanceCommitmentPaymentAdmission?, RealityStore.kt:714. Historical W01 payment job 160971802204 run 52060382077 independently reports same compiler failure. Not a transaction test failure; preserve all red logs. Android queued at this observation; no PASS claimed. Original Linux partial artifact 17956905829 ZIP 8e2a7168e0532777ef0031e14ef01b62c0e38a551cbf88a8c7858ccdd7ad49ab downloaded, CRC valid; WorkspacePlanReviewT2Test XML df65ea74f59942e2366badcf63770dcb182d04cb23560e0a7f020fb9a849182f 19/19 PASS; Reality not executed. B7 RED_FIX, not PASS. WAIT guard 52060493075 queued at observation; no functional write until new guard and exact READY.

## B1
Original exact7 candidate and prior evidence retained; mechanical compiler diagnostic confirmed in two original jobs.
## B2
Rename second local val to paymentAdmission, identical plan, binding, before image and idempotency checks. Separate legacy and beta paths preserved.
## B3
No architectural change or broad permission; use existing exact preflight and originally authorized CI.
## B4
Exact2 subset of explicit Diego authorization Sentinel_62fa39708ad88191878f85ffa5bfcfc0:
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt
- .github/workflows/faro-v5-beta-r3c4d4-finance-commitment-payment-directed.yml
Workflow permit count=2 only for RED_FIX_PAYMENT_COMPILE, maintains all tests, scope and selectors. No CI guard changes. Re-execute directed CI on new exact SHA and verify originals; retain original partial evidence and classify old fanout failures.
## B5
No scope expansion, no second blind retry, no owner or production changes. STOP until documentary guard SUCCESS and separate READY.
