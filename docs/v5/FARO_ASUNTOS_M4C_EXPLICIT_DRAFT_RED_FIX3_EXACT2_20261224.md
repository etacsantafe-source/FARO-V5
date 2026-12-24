# Asuntos M4C RED_FIX3 — explicit draft save exact2

Source 3b3ec6a2883fe43076c7a98ba14cbceea39a5536; checkpoint 31ad9d463d9bf94f4442e6fc3a26e5232169721b; guards 51644090147 and 51644111223 SUCCESS; writer RELEASED 4885. User approval exact7 Sentinel_7d16011d68d88191a4d26f5f06128eff includes both paths. No extension.

## B7
RED_FIX, not PASS. CI 51644090112 failed both font scales at c02 line166 waiting actual composerPort persisted draft. Producer SUCCESS. Original c01 2 PASS remains applicable (app code unchanged, test c01 untouched). c02 genuine empty-ID reuse, prior grant revocation and fresh query reached c02-reused; remaining steps not certified. Original red 100 artifact 17792333755 sha256 63bdcbac44c69f4ec83ae72ffbeb4a2699e5435c124521012d185cf0bb6027ee XML 3d4a3a05f1b0f26d58adf6ccab8b32e6d03582826d0ce258ba5f743f30b74167; 200 artifact 17792052623 sha256 c4eb21dc978fa1eb13dd2c1674a755393b6a46cb17f5712acda43df70053e8f4 XML 3df6d52a9d6b765da8e4a2b34659da60d14b17c21d0a6ff6041479efc213ec8a. CRC verified; screenshot b01-before-cleanup at 100 shows exact typed draft and keyboard, without save gesture. c03/c04 NOT_RUN.

## B1
Asuntos Chat query isolation and canonical draft identity unchanged. No business code edits.

## B2
Root cause deterministic: FaroV5ActiveChatScreen onTextChanged only updates local editor via ConversationDraftPolicy.edit; persistence calls composerPort.save only through explicitLocalDraftSave onSaveDraft. Certified S4ChatD13M5IntegratedAndroidTest.saveDraft calls edit, hideIme, click Guardar borrador then awaits composerPort.read. c02 omitted this required action. Preserve actual distinct-chat, draft, revocation and lifecycle assertions.

## B3
Reuse canonical existing Chat M5 certified saveDraft route and Android Compose test semantics (https://developer.android.com/develop/ui/compose/testing/apis). Close query before editing, input already visibly correct; hide IME, tap explicit save, verify actual persisted draft; require new explicit query before drawer selection. No bypass or direct store write.

## B4
Exact2 (existing authorized subset):
- v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4MatterM4CChatRadarAndroidTest.kt
- .github/workflows/faro-v5-product-first-asuntos-m4c-chat-radar-android.yml
No other functional routes.

## B5
GO only for exact2 after guard and separate READY. Execute c03 and c04 before c02 to obtain independent evidence on clean isolated phases even if c02 remains red; unchanged required XML sets, screenshot/APK identity, offline, API35 and fail-closed verifier. Retain c01 original evidence unchanged. No weakening, no G15, W11, production, Auto/Noche, real data, paid APIs, or Inicio changes.
