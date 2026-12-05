# W10E — authentic synthetic Kitchen planning inside SmartCompra

## B1
Reviewed b2983207e029352ef97decb6aebfcd67e16b8c4e, W10D scoped evidence in this checkpoint. P06 E06 and W10 demand Cocina inside SmartCompra. Signed v3 SQL16 already has canonical synthetic seven-day plans from W09 E3C2D, but the ordinary opted-in shell has no user-visible Kitchen itinerary there. The existing W05 mounted route maintains its own ticket, custody and official workflow; plain openStockOverview switches to legacy DEV root and is not proof of the signed SQL16 demo.

## B2
Reuse the same W09 technical enrollment, native single-owner proof mechanism and typed KitchenPlanningPreview (menus and exact forecast rows). New Kotlin shell view only hands these read-only values to user. Keep W05 P06 and underlying writes unchanged. No stock/receiving/production transfer, V4.4 broad grants or shared data.

## B3
Add separate singleton Kitchen-only gesture and foreground lifetime in the existing SmartCompra destination, under its own Cocina read-only subsection. Use existing durable signed root, pinned pointer and Kitchen-only ReadScope. No automatic check, no restoring grants, discard rows on pause/detach/expiry. Print authentic planned menus/date/portion, ingredients and estimated shortage/coverage (synthetic, not real stock); no claim of execution or actual inventory. Do not mount purchase/receive/consume/Apply. Preserve the separately certified W05 stock route and default activities.

## B4
Exact seven paths:
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W09Sql16NativeRadarReadConsent.kt
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W09Sql16SyntheticRadar.kt
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W10SyntheticKitchenView.kt
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevActivity.kt
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5SurfaceHost.kt
- v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/S4W10SyntheticKitchenAndroidTest.kt
- .github/workflows/faro-v5-w10e-synthetic-kitchen-android.yml
Real API35 font200 on ordinary isolated APK: verified synthetic setup, SmartCompra > Cocina, no data before distinct action; exactly the source menus/ingredient forecasts, closed again at pause. Verify no invalid write controls and APK no INTERNET, CI original XML exact SHA.

## B5
Separate successful READY, gate and CAS. No expiry bypass, fixtures as authority, production, APIs, user data, actual stock, funds or any physical device. Does not close all SmartCompra/W10 or W11.
