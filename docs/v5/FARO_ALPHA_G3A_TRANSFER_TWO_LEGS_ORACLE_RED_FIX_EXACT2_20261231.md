# G3A Alfa80 — transfer two-leg oracle RED_FIX exact2
## B7
Source 5d00d9fa19c7bf60cb05931fb9f9a7a0a456926a, guard 52974893265 SUCCESS, WAIT ececdd3fd6648c347ce2f700782a747c9a62354f guard 52974968756 SUCCESS. Native run 52974893101 job 164019592741 FAILURE. Original ZIP artifact 18335938222 SHA256 118c87c7ed84d45c14b6a0a348b22c7177a4bb5bbea57889c1bff83f1fbf5f9a downloaded/hash verified. Original 5/6 green: donor79-finance, donor79-stage, donor79-installed, populated80-finance, clean80. Synthetic canonical digest identical e24b04d815523a067f1e5a75e06c8fdf83042e53e0b93698cf1aa42fdea7e1b4; signer 341994c516d63020da91c168f1d46fabcd5f5af4d32e1275e854c6e6aa0e6282; candidate SHA c6069fa557c9aa133a437e8d4a39735ffba1f040213ca2f902367a5ee0d51b32 not released. Coexist80 failed exclusively at G3AApi35Test.kt:104 through :112, expected 8 actual 9. Prior temporary/saved send+local read, income, account, expense and transfer receipt status passed preceding assertions. Transfer amount assertions and discard/recover/invalid cases did not execute.
## B1
The authoritative unchanged Sql16DevFinanceTransferAdmission.BetaTransferLedger.checkAfter requires revision exactly +2, two legs, unchanged prior entries/accounts, exact single link and debit/credit amounts. Prior native FaroV5BetaAndroidFinanceTransferApi35Test.i03AtomicActualTransferOneReceiptExactTwoLegsAndLink explicitly expects 4→6 and one receipt. The G3A test passed +1 for income/account/expense, then incorrectly reused +1 for transfer. No evidence production defect; do not change Finance engine.
## B2
Test must assert +2 for transfer only, preserve exact balances and existing receipt assertion, strengthen with unchanged accounts/entries, exactly two new legs, correct kind and account, both 2000 minor units. Other assertions, recover/discard, no-apply and Free gate intact.
## B3
Correct the test oracle, not production. A one-legged or duplicate row must fail. Original 5 green preserved as historical evidence. Since rejected candidate APK itself was not retained, the publication gate must bind actual signed candidate to fresh 79→80 synthetic fixture, not transplant evidence onto a different APK, only existing directed run with one Android mount; no historical Finance recertification.
## B4
Exact2 subset of G3A exact20 previously authorized Sentinel_f21c609407f48191b1eb2fc1f96e387b; user continuation Sentinel_16326f23a3948191a7f2b80022b074b6. Only:
- v5/app/src/privateAlphaAndroidTest/kotlin/ar/com/faro/v5/app/FaroV5PrivateAlphaG3AApi35Test.kt
- .github/workflows/faro-v5-private-alpha-g3a-groq-finance-update-directed.yml
Workflow additionally requires literal two exact paths, retains all native and publication checks. No production functional path changes.
## B5
Validate test fields against existing contract, YAML and embedded Bash, exact preflight and guards. No assertion weakened except corrected +2 matching canonical contract, no skip. No actual provider usage, real data or paid API. Publication only after original green and signed pair verified. Stop on another red and diagnose.
