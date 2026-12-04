# A3C1 · Panel de lectura autenticada dentro de SmartCompra

## B7 — PASS acotado DEV
SHA d71a280e5d3af7fd14a07f6684da1710d0c33f58; guard 47234962360 SUCCESS; [CI 47234962375](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47234962375) SUCCESS. Artefacto original 15787678431, ZIP SHA-256 77831427d90b22013cb504245dd8891f58bde83f2fa25d2984233038848863ad.
- app/build/outputs/androidTest-results/connected/v2CoreDev/TEST-test(AVD) - 15-_app-.xml · SHA-256 f8bdea1cd292dd2572d583c5178e60629d0230ea13dd20b63a8b7f9789e2c337 · kitchenReadsRealSql16ReceiptsAtFont200AndRevokesOnPause, kitchenDeniesMissingTicketAndDoesNotCreateSql16Root
- maintenance/build/test-results/test/TEST-ar.com.faro.v5.maintenance.Sql16DevOwnerOperationPhaseBindingT2Test.xml · SHA-256 1813e7f4b68e724c43043d10c14cf4856d924d1bb6d6fb583ac68bab6561a1d3 · a3RecipeSaveCommitsCreateEditAndRetriesSameReceiptWithoutSideEffects

2/2 API35 a fuente 200 %: imagen JVM autenticada (no APK principal), cutover y pin local en Android, dos recibos nativos SAVE y PLAN, faltante calculado y visibilidad revocada en pausa y recreación. Sin ticket no abre ni crea root. Regresión JVM de SQL16 CREATE/EDIT/reintento 1/1. El RED_FIX d7575a2c dispone la CI previa que sólo había compilado JVM. A3C1 global sigue OPEN: no permiso de mutación desde este panel; se probarán Review/Approve/Apply de recetas y menús, luego preparación e historial. A3D pendiente. Sin producción ni G15.
