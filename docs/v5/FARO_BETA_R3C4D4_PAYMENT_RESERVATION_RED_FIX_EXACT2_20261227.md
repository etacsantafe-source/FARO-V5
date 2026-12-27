# FARO R3-C4D4 · RED_FIX attempt reservation exact2

## B7
Source 50212c96a9203ee8dc68032d7438ac92b05622c3, guard 52062023732 SUCCESS, WAIT_CI 8dc9993e9f2c86ab3279b4e2eb91ad490bd3db20, guard 52062130328 SUCCESS, writer RELEASED 5364. Compile redeclaration fixed; CI52062024672 Linux SUCCESS 35/35, original ZIP17956818761 SHA256 8b15ae06effae921fb013ba212425d7fbaa9dba9d003ccffbcd1727e09f23693, five verified XML counts Workspace19, Budget4, declarations4, lifecycle4, payment4; no failure/error/skip. Android genuine failure (not infrastructure): l02/l03/l06 return Unknown on first payment APPLY (commit helper line233); l01 and l07 pass. Original ZIPs downloaded CRC/digest checked: A17958041885 fbc7894150da0d4fd51a0769aa6385e187fbf63fc31a818b1713e72b9da6a3f8 XML f473016d0ee671dc885f48b970023e4297ecfa51ea501321edd2f799cea48367 1/2 PASS; B17957223878 8ab0a401635cf09af2546c3b27cea0c28e370c0ec3503d0f20582833a17acff8 XML a2d04abb5f48190147052c14b78a98bd2a9005bf530518ed9babfc555c2b185d 0/1 PASS; D17956894028 12c84535ab79bfe8d4e85d5371c32034fc549dce5a9cb4731a0db001298df1f1 XML 1172f2d4364bf5c4ad9d1a155f7100f44b932ca286c1f9aea8c386c47b563e69 1/2 PASS. Remaining Android C/E/F still in progress at observation. Automatic historical fanout 53 SUCCESS 29 SKIPPED after exact same-SHA jobs retry W05 SQL14 job160977033825 and W01 transfer job160977038049 HTTP429 before tests; zero outstanding historical red at observation. Preserve originals. B7 RED_FIX, not PASS.

## B1
Source RealityStore.kt:753 chooses planningCreateEditedAt 0 for typed exact Finance account/entry/transfer/commitment and SmartCompra, but misses paymentAdmission. Payment has valid checkPlan/canRecord yet reaches fallback checkNotNull(matterCreateSql16Dev), which is necessarily null under exclusive payment profile: this throws before resolving PREPARED identity. Reviewed coordinator returns Unknown. This explains successful OPEN_REVIEW/APPROVE and denied/no-effect tests, failing all positive payment APPLY, and is a concrete separate cause from prior compiler redeclaration.
## B2
Add paymentAdmission != null to typed no-planning-date branch; retain all exact scope, plan, image, receipt, expectedRevision, duplicate and commit checks. No changes to prior profiles or test assertions.
## B3
Reuse existing exact Finance reservation mechanism; no second apply, fallback, simulated receipt or weakened grant. Exhaustive review of financeCommitmentSql16Dev and local commitment references confirms separate new admission was omitted only at date dispatch.
## B4
Exact2 existing explicit Diego approval Sentinel_62fa39708ad88191878f85ffa5bfcfc0:
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt
- .github/workflows/faro-v5-beta-r3c4d4-finance-commitment-payment-directed.yml
Workflow accepts exact2 for explicit RED_FIX_PAYMENT_RESERVATION marker, same all real Android and impacted Linux cases. No old guard edits or skipped failing tests.
## B5
Wait own guard SUCCESS and separate READY. If new evidence contradicts diagnosis STOP and inspect, no blind repeats. No payments external, real data/stock, G15, production, Auto/Noche/main/V4.4.
