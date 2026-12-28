# R3 Chat · focus preflight correction, sealed APK reuse · RED_FIX exact1

## B7
RED_FIX, not PASS. Source 611dc550ba894db84cc93a27a3524c6b32f96d0f tree923beac8b5d88c025911518318ca68ee12b1946e, guard52203592283 SUCCESS, READY d998aa08e0d4f811a5acda19d2e47f5d42aa52e3 guard52202646807 SUCCESS; WAIT d9a2185f19e63c0de051941b7628d9f210d10461 guard52203674401 SUCCESS. CI52203592441 build-and-jvm job161430814143 SUCCESS. Android read job161434179574 and mutation161434179648 FAILED before instrumentation, acceptance skipped. No Android XML original, neither case executed. Original ZIPs downloaded and verified CRC/digests: read18012869978 64117550504abdb0643590a39d095b8c5353c62b6f180e357686ee948d7aeacf; mutation18014016655 a2f440afbf6d7ff63b6d887f3fc1fefa02983bdd75ea68181e973af2a2076561. Both contain power, keyguard, activities and windows dumps for exactly three attempts, UTP offline verified. The read lane has valid mCurrentFocus NexusLauncher in activities-1/2/3 and awake/keyguard false; mutation activities-1 setup then activities-2 null and activities-3 actual resumed/focused NexusLauncher unlocked. windows-1/2/3 do not contain mCurrentFocus (API35 output). Script searched windows only, exited test health before adb install. Deterministic harness oracle defect; no rerun same unchanged script.

## B1
48/48 JVM original downloaded ZIP18013951858 digest36855b47b249c362c19498e9fbda0f8268b7a6cf7a8128866180be4b4a09b9cc, six XML: Composer 3 472e70a50d1d45180c5b7bc139ae7eff586049fb1b06faf672493cac5ed4001c; Draft 16 fb9cbfcd644471adcd05e16e2b391f3078c7ece6e9c691f88cf7865472daa0b9; Selection 5 f6dde1cc279ccb48bdb35b39f28f511ff1637c6c914df865eaa50edaea7b2a4c; Store17 41ffb64e51e0de5a8ca5351c044488cbe608af4ee546526a15e4e3a389457dd6; ExistingSchema4 97156a76bff9dae1bf6addd3a1569910abe8117d878e9ca61f4787d7add5acf2; MaterialAdmission3 ae21a070eca2600235f11cb98368f035d64d84d45d53ceac6127d091759c7e11. Sealed original ZIP18014281074 SHA256 c84ca103a5d388e39d32693af8a28b66a1e07cad4cf24e37ffb7a70a5d85192f, manifest and tar member hashes verified. Original app APK 72950496 bytes SHA256 2192e006e33ba3ee6d288774d423c59d15c595259077ae4e7d01afdfd1bb567f; test APK4334417 bytes SHA256 a1c1245c68281bbf3441b72ea26f4521fb05dfdb72ce3a1610f5829e602582fb. Source exactly 611dc550ba894db84cc93a27a3524c6b32f96d0f, variant v2CoreDev. Reuse originals not relabeling as new SHA.

## B2
Fix focus oracle from the actual API35 activities dumps with focus/resumed consistency, awake and keyguard false, no ANR/error, bounded 3 checks. Preserve all captures. Guard source+workflow-only differential, no Kotlin/tests/other build inputs changed, use exact prior artifact/run ID and UTP cache, SHA and manifest checks, original device bytes; new harness SHA distinct. Do not recompile or rerun certified JVM. If prior cache/artifact unavailable STOP, no implicit substitute.

## B3
CI Resilience V1/V2 and certified Cocina M4B2B prebuilt workflow. GitHub Actions download-artifact cross-run uses actions: read and github.token read-only; explicit exact artifact by source, run ID, attempt and digest; no third-party service, no secrets copied, no broad permission. Retain source and harness identities.

## B4
Same unit S4_BETA_R3_CHAT_WORKSPACE_READBACK_DEV, exact1 subset of original user approval Sentinel_b287b4f7a4788191867fc9f5bcd11238:
- .github/workflows/faro-v5-beta-chat-workspace-readback-directed.yml
No Kotlin, tests, guard, writer or historical workflow delta. Human approval already covers same literal route and chained CI/correction.

## B5
Re-execute both NOT_RUN shards 5+6 with unchanged original APK pair and UTP hash. Keep exact selectors, per-shard XMLs, installed/pulled app/test bytes, aggregate 11/11. Verify only workflow and explicit D0 docs changed since original source; 48/48 JVM original inherited by exact binary inputs. Prior failed shards remain originals. No PASS before new guard and XML; stop if preflight fails.
