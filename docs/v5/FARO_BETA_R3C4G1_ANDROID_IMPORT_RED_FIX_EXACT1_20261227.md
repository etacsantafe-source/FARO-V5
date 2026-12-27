# C4G1 Android test compile RED_FIX exact1

## B7
Initial source 220370d74885e1f0e29b84a67510833d0c99e879 guard52155852202 SUCCESS, WAIT_CI ea387e01afaec330773c19b4907d9261f5784ed9 guard52155921506 SUCCESS. Directed CI52155851658: Linux job161277222009 SUCCESS, original 8/8 XML artifact17993839725 SHA256 ZIP 36ee7993db7bfe81ca00c976642ec94560d2f6db3fdab2533aba3496fa5c9e45, XML 4a6c9bfa85eebbf726a39f385ce45e36632a733cf090fbf70bde4c8b7c7484cd. Android job161277222295 failed compileV2CoreDevAndroidTestKotlin before emulator; unresolved BetaWorkspaceIntent line57. Android NOT_RUN, B7 RED_FIX, do not claim PASS. Retain original run.

## B1
Original C4G1 B1–B5 exact11 remains valid, main/maintenance compiled; Linux donor eight originals verified.
## B2
Workspace types BetaWorkspaceIntent/BetaWorkspaceContext/BetaWorkspaceMutationResult defined in ConversationWorkspaceStore.kt, test imports only WorkspaceRevisionSnapshot. Add missing explicit imports. No change to test cases, assertions, runtime code, guards or permissions.
## B3
Existing C4E/C4F3A test imports ar.com.faro.v5.workspace.*; equivalent explicit imports resolve namespace with existing Kotlin JDK21/Android compile. No dependency or provider changes.
## B4
Exact1 within original authorized exact11: v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/FaroV5BetaAndroidKitchenMenuApi35Test.kt. Separate READY after guard, existing CI RED_FIX_C4G1 support exact count.
## B5
Recompile and run same five original API35 cases, exact XML and SHA. Existing donor Linux unchanged; original retained; CI may reexecute same donor due workflow trigger. No hiding failures.
