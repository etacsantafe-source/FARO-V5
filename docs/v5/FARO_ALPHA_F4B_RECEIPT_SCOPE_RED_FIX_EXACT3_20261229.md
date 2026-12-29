# F4B · RED_FIX exact3 · receipt scope / bounded native oracle — 2026-12-29

Base HEAD 18b2030d7b6ee7a7a82cfe55a7e1e69531c8a83f; antecesor funcional dd6f466e951e622aa4639c16815c79863138d791. Autorización humana exact18 USER_EXPLICIT Sentinel_48b871daa15c81918c1fd75ee755bf96 replying Sentinel_606bf0118cd08191a71182819871f876: Autorizo F4B exact18 y encadenamiento; exclusivamente tres rutas contenidas en ella. Sin release, datos reales, migración, otros owners, Work, servicios ni cambios de guardia.

## B1
Original CI 52598000158, job 162756254203, FAIL a01FloorPolicy, a02–a04 NOT_RUN. Original ZIP 18179222497, SHA256 3cc8689f0843c6d59bd765f17ed8e8757cbb813716e51cf72721569f05abe57c, CRC OK, source-sha exact. Guardias 52598002018 y 52598289687 SUCCESS. SDK, dos ABI, APK firmado y montaje, arranque y foco PASS. Log: first floor preview produced; confirm dispatched 19:55:22, READ and RESULT_RENDERED 19:57:26, a01 timeout 19:57:54 waiting Registro guardado at test line 227. No complete passing native methods; prior 19/29 unchanged.

## B2
Source RealityStore.commit calls requireActiveScope with exactCommitmentPayment=true and exactHouseholdNeeds=true but omitted exactProtection=true. requireActiveScope owner switch picks exactProtection for this admission; default false. Therefore native execution of the protection binding cannot finalize receipt even when earlier owner checks and mutation succeed; transaction rollback/recovery is fail-closed. Not an emulator or compile problem. Source shows existing check(scoped owner, promoted transaction, effect==transactionId, receipt/plan fingerprint, empty outbox), all retained. No claim of actual rollback proof from failed instrumentation alone.

## B3
Correct the missing exact protection argument only in the shared receipt finalizer, not generic material admissions, not bypass or retry. Capture synthetic terminal status in test instead of silently waiting for an impossible success. On this actual runner, initial enrollment/read+first confirmation took ~10 minutes; 4 mutations in a01 and remaining grouped cases cannot reliably fit 900s method/65min job. Increase outer bounded ceiling to 2400s/method / 150min job; per observation up to 240s, explicit terminal status fails immediately. Success ends normally; no automatic rerun.

## B4
Only literal candidate paths:
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt
- v5/app/src/privateAlphaAndroidTest/kotlin/ar/com/faro/v5/app/FaroV5PrivateAlphaProtectionApi35Test.kt
- .github/workflows/faro-v5-private-alpha-f4b-protection-directed.yml
Run the same four real native methods with same 7 operation proof, assertions, exact receipt recovery, separate negative cases, same APK and emulator. Correct exact3 source/permit checks in workflow, retaining all original path triggers, signer, scope, artifact and source checks; no extra historical runs ordered.

## B5
Adversarial source review: receipt finalizer permits only the current exact writer, requires verified scope owner, active SQLite transaction, matching promoted identity, no outbox, protection effect followed by postimage/receipt witness and commit fence; no new independent authority. No weakening test assertions, no skipping a01–a04; test now reports observed status and catches ComposeTimeoutException as Throwable; terminal status checked only after busy=false. Original evidence recorded; local visible diff only, Android proof pending. Same-root update and full Finance release remain separate. Do not rerun if another equivalent RED; STOP and diagnose.

## B7
RED_FIX not PASS for dd6f466e951e622aa4639c16815c79863138d791. Android original 1 FAIL / 3 NOT_RUN. Evidence original artifact 18179222497 / SHA256 3cc8689f0843c6d59bd765f17ed8e8757cbb813716e51cf72721569f05abe57c. Both protocol guards green. No certification gained; 19/29 remain. READY only after this documentation guard SUCCESS; B7 only after original Android evidence on corrected SHA.
