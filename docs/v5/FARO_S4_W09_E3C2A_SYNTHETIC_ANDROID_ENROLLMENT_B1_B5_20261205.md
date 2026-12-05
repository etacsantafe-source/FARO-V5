# W09 E3C2A — English/Spanish DEV technical enrollment; no source authorization

## B1
Reviewed base f702d86e3ba51c9e5f06d3d380c0e331ce650d29, guard 47504821284, writer RELEASED 3322 and blocked C1C permit. Authorization 2026-12-05: exclusively synthetic local SQL16, same isolated installation, no production, no existing device or data transfer. Reviewed E3C2 handoff, C1B/C1C original proof and W05 A3C1 no-ticket denial. No existing launcher-owned trusted SQL16 input: kitchenDevTicket assigned solely in instrumentation; the W09 fixture is instrumentation-only, and no runtime reader can discover a root. Existing owner can authenticate a pre-cutover image with independently supplied operation/seal and bind exact generation, sequence and inode pin under the root lock.

## B2
Keep V4.4/FARO stock, production SQL and payments untouched. Reuse the P2 bootstrap image, existing-tree/no-replace Android transport, reservation and verification under root lease, without altering their rules. Reuse the offline image-producing primitives and synthetic SQL seeding proven by C1A/C1C as a build tool only; do not call a test APK, instantiate any authority/ticket supplied by instrumentation or convert Kitchen ticket to Radar access. Retirement of a DEV generation must not be presented as production migration.

## B3
Selected: an explicit DEV build lane packages a distinct synthetic bootstrap bundle and manifest generated in CI from fresh private scratch. The signed target APK is the trust boundary for the expected archive hash, seal, operation and full expected target pointer; no extras/URI/folder scan/import or first-use stamp of discovered SQL content. Native setup is an explicit foreground gesture and entry point, off main. A fixed, uniquely named app-private no-backup folder is accepted only as a clean new setup or with the pre-existing Android Keystore MAC of the independent setup receipt (including APK descriptor identity and inode pin). APK without the opt-in assets stays unavailable. MAC key is not part of the APK or files. Readers do not create receipts, recreate lost keys, reuse foreign/old epochs or overwrite pending roots. Compiled Android app remains offline, debug-only, exact ORIGINAL_DEV package. Discard auto-install on startup, relying on package/app ID alone for owner access, retaining a mutable grant, and calculating the expected seal from the target root.

## B4
Exact candidates (same package):
- v5/maintenance/build.gradle.kts
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevSyntheticEnrollment.kt
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W09Sql16SyntheticSetup.kt
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevActivity.kt
- v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/S4W09Sql16SyntheticSetupAndroidTest.kt
- .github/workflows/faro-v5-w09-e3c2a-synthetic-enrollment-android.yml

Setup must use v2CoreDev APK assets with a unique name, sanitized bounded extraction and authenticated history, exact target (generationId,sequence), fsync and pin receipt under setup ownership. No generic public grant; launcher technical state is not permission. Tests: launch actual normal DEV Activity at API35 font 200%, root absent before explicit setup, successful fresh install and revalidation in new Activity, no Kitchen grant; unregistered/partial or replaced enrollment denied (no recovery stamp). Verify bundle exclusion from test APK input path and INTERNET absent in target. CI original Android XML required by SHA. UI Finance/Need/Evidence grants, snapshots, rotation and composition are dependent E3C2B work; do not claim E3C2/W09 global in A.

## B5
GO synthetic technical enrollment only after this commit's guard passes and separate READY exact7. Negative boundaries: strict size/path and duplicate limits, no following links or replacing preexisting roots, no implicit grants, no auto reset on interrupted bootstrap, no root search, no production data or SQL16 app activation. One explicit setup with lock/revalidation, no orphan adoption, no unsafe deletion; technical receipt does not grant Kotlin business APIs. Check stale activity/context before publishing UI; bootstrap completion itself cannot authorize data. Reuse exact image verifier for five stores and pin, including reopening; no weakened paths or grant reuse. W10/W11 still gated; Moto G15 not run.
