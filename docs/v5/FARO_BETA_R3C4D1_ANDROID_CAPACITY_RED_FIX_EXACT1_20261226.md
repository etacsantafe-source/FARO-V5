# FARO V5 — R3-C4D1 RED_FIX Android CI capacity, exact1 workflow only

## B1
Source 8958b7c7d9e65aa826e831873c17e43a7c34e917; CI52033271642 job160884580460 canceled at 90-minute job limit. Original log 00:56:37 started 0/14, 01:03:57 1/14, 01:31:27 4/14, 02:08:47 8/14, all 0 skipped/0 failed; 02:14:06 canceled and artifact upload reported no XML. No Android case is B7 certified without originals. 38 Linux original PASS ZIP17944994773 SHA256 137a4d63e98f96156ecc1112854be178e044a50a96ad1d364895562a8f6f7dcc independently verified. Source guard52033271845 and WAIT guard52033368999 SUCCESS. Historical W02-C compiler OOM before tests (job160884585942), isolated retry job160891208700 SUCCESS; not a transfer defect.

## B2
No code/test change. Full original Android selection of 14 cases (I01–I10, G04, H03 H05 H06) must be executed with original XML, because the single incomplete job flushed none. Do not repeat Linux 38/38; exact source diff will be workflow only. Split the selector set into four isolated API35 matrix shards with fail-fast false, existing Gradle compile/Android instrumentation and per-shard original XML exact name/count assertion, unique artifact names. Each shard stays below original 90m limit with observed per-test durations of 2–13m, separate runner/emulator preserves fixture isolation. Matrix runs in parallel; no test removed, no product behavior or oracle changes. Existing Gradle flow compiles per shard rather than fabricate XML or attempt unverified APK injection; only affected Android jobs, no new service. Preserve original Linux and red run reference.

## B3
Rejected repeating the same single 90-minute job or declaring eight log-only successes certified. Splitting uses existing GitHub Actions matrix and Gradle TEST XML; no guard changes. GitHub Actions matrix/fail-fast documentation https://docs.github.com/actions/using-jobs/using-a-matrix-for-your-jobs; artifact path remains authentic instrumentation results.

## B4
Exact1 correction within already authorized R3-C4D1 exact7:
- .github/workflows/faro-v5-beta-r3c4d1-finance-transfer-directed.yml
Four shards with disjoint explicit method selectors, union 14. Separate artifact, validate exact class/method names and no failure/error/skip. Linux job skipped only for this fix marker, retains original evidence. Original functional SHA and test source unchanged.

## B5
GO only after this B7 RED_FIX doc guard SUCCESS and separate exact1 READY/preflight. Original human exact7 includes workflow and technical CI correction; no new functional paths, no production or other implications. If shard fails, preserve all other successful XML, diagnose exactly that shard and never restart all by routine.

## B7
RED_FIX, Android job canceled due timeout, not a functional failure; 8/14 log completions only, NOT_RUN_XML for all 14. Linux 38/38 original certified and retained; B7 global scope pending. No PASS declaration.
