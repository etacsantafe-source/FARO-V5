# W10C — explicit durable local draft, no send

## B1
Reviewed base 88b3c94f63e6a7169db775b20341efe999d6764c. P06 and W10 require continuity. FaroV5ActiveChatScreen currently holds edited text in remembered state and saves it through Workspace before sending. Free navigation without an explicit save can therefore lose unsaved edits. W10B certifies independent conversations, not draft persistence.

## B2
Reuse V5 ConversationDraftPolicy.saveRequest/acknowledge/reconcile and existing canonical ConversationComposerPort.save. The existing generation, expected revision, authority token and material write gate stay authoritative; no V4.4 broad permission or restored Compose plaintext.

## B3
Explicit Guardar borrador action only in opted-in isolated S4 DEV. No auto-write on navigation, no send, no egress or Apply; one idempotency key per human tap while RESUMED, owner callback reconciled only within same session. Stale state retains conflict review; unknown result blocks blind retries until reopening canonical owner. Never signal success before valid acknowledgment.

## B4
Exact five paths:
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ActiveChatScreen.kt
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5TextComposer.kt
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ShellNavigation.kt
- v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/S4W10LocalDraftSaveAndroidTest.kt
- .github/workflows/faro-v5-w10c-local-draft-save-android.yml
Real API35/font200: type synthetic draft, confirm absence from the timeline, save explicitly, move to Inicio and reopen after Activity recreation, check exact canonical editor text with no message sent. No physical device testing.

## B5
GO after separate READY and successful guard; demonstrate nonblank/dirty gating, no change to canonical owner or auto-night and no text sent or shared. No W10/W11 global claim, and no automatic preservation of unsaved edits.
