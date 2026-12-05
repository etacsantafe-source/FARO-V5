# W10B — distinguish "Nuevo chat" creation from an existing conversation after Home restore

## B1
Base 7717b533bb2f9da22660274333440fd2a3496711, W10A original PASS published in the same checkpoint. W09 archived original 15932521153 was red at a test demanding exactly one tappable `Nuevo chat` after restoring Home; did not prove the footer was absent. Verified canonical `ConversationWorkspaceStore` creates an item titled "Nuevo chat", also the visible `FaroV5ShellDrawerContent` footer action name. Scope is UI disambiguation and real Workspace post-restoration evidence, not owner/lease relaxation.

## B2
P06 E01/E09 and UX01–05 require Chat landing and unique root; retain the visible approved footer "Nuevo chat", while distinguishing creation from selection (e.g. plus icon and unique accessibility label). Keep `createAndSelect` including its existing confirmed receipt/state decision, and old historical UI default outside the S4 DEV opt-in. Preserve pinned/recent policy. V4.4 broad/implicit selection not reused.

## B3
Use a single action with distinct accessible semantics and clear disabled status when canonical owner is loading/unknown, rather than hiding the action or matching the title as a selector. Keep state gating; no automatic retry on uncertain selection, no stale chat optimistic activation, no changes to existing grants or root. Navigate from actual restored Inicio, distinguish action from existing default-titled conversation and verify new canonical Chat independent of prior local content. A local synthetic message is test-only/offline; do not claim persistent unsent draft (known separate delta from existing editor semantics).

## B4
Exact3 routes:
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ShellNavigation.kt
- v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/S4W10RestoredChatDrawerAndroidTest.kt
- .github/workflows/faro-v5-w10b-restored-chat-drawer-android.yml
Actual isolated API35 font 200% original CI XML: existing Chat with one synthetic local message; go to Inicio and recreate, explicitly reopen; distinguish footer semantics vs existing title, create a distinct real Chat and show prior message not present, Drawer can still enumerate both. No source lookup or egress. Relevant failure left as RED, not a simulated owner result.

## B5
Only after this audit guard SUCCESS + exact3 READY. No changes to production, Work/Codex, SQL16 production, G15, applying owner writes, external API or checkout. This does not close W10 integration or W11. Unsent draft preservation and owner panels/review lifecycle require separate scoped plans.
