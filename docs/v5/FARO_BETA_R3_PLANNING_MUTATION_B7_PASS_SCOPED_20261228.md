# FARO R3 — Planning mutations B7 PASS scoped DEV

## B7

Source e7f793f412d8ce3e174d2d0908fc2b3620fcba57; exact remote staged tree 3e0c55081e781793bdc08cea444f069b08fb1eb9. READY a67bbfac6f1a34d35e667fee7d6f07472df3560b / guard 52380235244 SUCCESS. Code guard 52381652256 SUCCESS; WAIT d8c8779785ea32a43bccf96475421e87b0dce8d7 guard 52381952455 SUCCESS. CI [52381652684](https://github.com/etacsantafe-source/FARO-V5/actions/runs/52381652684) attempt2 SUCCESS, sealed build and acceptance job162046527620 log FARO_BETA_PLANNING_MUTATION_ANDROID_API35_PASS 9/9. Exact6 user approval Sentinel_eb0e51e32440819191c7e4b77c195b54. No unauthorized paths.

## Native originals independently verified

All 9 distinct XML original cases (five new + four affected CREATE regressions), no failures/errors/skipped, exactly one test per shard; downloaded archive SHA256 matches API, ZIP CRC, original XML exact class/method, source/harness SHA and original APK pair verified before/after installed device or confirmed absent after UTP. Sealed build archive 18085829352 SHA256 abb595c1d2245ea58a2aa489edfe77a152f9bc238757ffba9e895eafc8da5e02, manifest hashes rechecked and both exact APK bytes verified by extracting original tar: app cc4f78a40c4d1ca7221c25833ccb27a86aa7fba01533f5deef291717a017fa4f, androidTest cd360b954aaad5000fe5e07256babb7c48759bdbb86ef2f3f04629ddd6f6f00e. Both same APK source in all accepted shards.

| Lane/case | Attempt | Artifact | ZIP SHA256 | XML SHA256 |
|---|---:|---:|---|---|
| create-regression-1 p01TwoCreatesEachActualReceiptAndOtherOwnersUnchanged | 1 | 18087562396 | a3066ad132a83ddd54891771cc97fd0c65609d6d91dbf7585c4398e486e7bdfc | 35f7729a591186cba341e0b800fc6d7d49c372062b3ba6ed24e0c33ad4f1910d |
| create-regression-2 p02ExactIndependentGrantsWrongRootChatRevisionAndReplay | 1 | 18087790761 | aa67e4a6a00269a541e5f95ecc60c90fa2cb2390b35d6e8dc3376f02ec77b2d2 | ce83f87e7446941f913e5fbb5a8c47f9feabbb1d6a432fab72cb10de16a11cc9 |
| create-regression-3 p03AckLossReopenAndRecoverActualReceiptWithoutSecondApply | 1 | 18085563911 | 35bf63ec9828bfb75b22e4918baee49962a85625cde2e0cc52a8dd50b67a1869 | 1f0ec77b029678245813263b8ede01891ef35b571a58a521ff1caebeb949fdb8 |
| create-regression-4 p04RevokedBeforeCommitAndAndroidLifecycle | 1 | 18086432793 | 9ddefa8af62f7d3802b3ba4fd92576f678676279f7502e6aaa4706e17094bcf6 | 98af710ee4ecc714296d47e8ffc7a37f3946a80a9e3cf1312917b9d8af66ca1f |
| mutation-1 m01ObjectiveEditLifecycleHistoryAndStepsActualReceipts | 1 | 18088480545 | 690b32168178505a78e252ed63f2d3a8d4774317819c0822195e99f543b6e1e2 | f4697d76c81ad56b43b1b405db0f73efb10e66f4986fc328ec921e09b4735e7c |
| mutation-2 m02MatterEditLifecycleSnoozeActualReceipts | 2 | 18086989789 | 4648579155fc96cb002f6be876ffa2442317aa2992706dbabc1d139eede5e58d | bf086d154c375633654c5ba6c1707d7d3bb986ebe837ea9a21fc41cb88ad6f51 |
| mutation-3 m03ObjectiveAckLossRecoverOriginalThenLaterMutationFailsClosed | 1 | 18086448808 | 682af54baf487af98ef85dcb3c9925df980dec13e5095a8abdcadcec669ea456 | 8ef1a6fff06e9a912e4fca84fd3b1c45fab9968c5313b71105b87e5a1b66f8f7 |
| mutation-4 m04MatterAckLossRecoveryAndRevokedMutationNoSecondApply | 1 | 18088031042 | 498952d2315d4c3e5cfdf6d8934aede411581d0c605e9ea2de1482dfef103457 | b80e3610da56326cd159015a1d7e7f9d77401e5d5d53c8e68d31700eafc3cddc |
| mutation-5 m05MutationExactGrantsStaleWrongRootAndScopeDenials | 1 | 18088395349 | 3f1ee904494505d14dc12458c806953dee35e41ac048a27dd34445b4f51b2c0f | d4f8c01adff3e6337cbf84a7dfa08b34f109b51475d393131ad428128f98f7b8 |

## Adversarial result and exact operation disposition

m01: objective.update (edit title/detail/priority/date, progress/correction, step add/remove), objective.lifecycle.set (PLANNED→ACTIVE) true receipts, 9 unique committed receipts incl 3 creates, exact revision and unaffected owner/record/schema, actual readback. m02: matter.update, matter.lifecycle.set (OPEN→WAITING), matter.snooze; 6 unique committed receipts incl 3 creates, exact histories/reasons/dates, no unrelated owner or schema change, stale lifecycle denied. m03 and m04 authenticated lost acknowledgment recovery original receipt without second Apply, later changed Objective UNKNOWN and revoked Matter fails closed. m05 wrong grant/root/chat/revision/timestamp/unit/fingerprint, links/Undo out-of-scope, no-op, duplicate/no extra effect, Android lifecycle. p01–p04 CREATE regressions preserve own IDs, separate grants and recovery. Historical unchanged Objective/Matter owner engine 19 unique JVM originals (11+8) already verified in preaudit; no rerun or count as new. No UI integration, cross-owner links, generic Undo, production or real data, no physical G15 or SQL17.

## Infrastructure red retained (not functional failure)

Attempt1 m02 job162028308276: original log shows emulator device offline during VERIFY stream/pull before instrumentation, three captured attempts, no XML (NOT_RUN). Original red archive18085389411 SHA256 4c73e4e8742357a5d5a5e8c1c5be2b18fe757220241439bc2443b483a6029b1a CRC verified. Re-run failed jobs only after eight green, no recompile or source change; attempt2 job162039433174 SUCCESS with exact same paired APKs, unique m02 XML original above. No failed native assertion observed. Preserve red and original job log SHA256 3c6b1a7ec10887e9f6270873ed3455a38b0bc73abd108f6f253ce0874a453c85 (decoded log capture). Local prior strict YAML/shell/Python/selector and oracle checks documented in WAIT. Actual Android build SUCCESS, only scoped tests counted.

## Matrix and continuity

Only 5 exact previously pending operation rows advance to B7_SCOPED_AUTHENTIC_BETA_DEV_BACKEND_UI_PENDING: objective.update, objective.lifecycle.set, matter.update, matter.lifecycle.set, matter.snooze. 50/180 scoped backend pass, 130 pending; UI and beta overall remain open. Next Guardados grouped 8 contracts with separate exact12 preaudit docs/v5/FARO_BETA_R3_BOOKMARKS_EXACT12_NO_READY_20261228.md NO READY; no functional code until guard and explicit human approval of exact paths. Permit BLOCKED zero paths; writer release expected 5656. Final documentary guard required. No physical campaign or global acceptance.
