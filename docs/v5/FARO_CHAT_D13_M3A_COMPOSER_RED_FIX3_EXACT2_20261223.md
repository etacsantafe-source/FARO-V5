# Chat D13 M3A — RED_FIX3 exact2; conservar tres PASS originales
Base 60c5fea20cbf6ada10d7a05b57d2ada0f1848b9c; guard 51488613022 SUCCESS; B6 fe8318b4751f8d8225bc2ee3220e4ee1f2af0505; CI 51488589904 FAILURE.
## B1
Reutilizar autorización exact4 Sentinel_05e1cf1a5a448191b289b4e8697ac09f y B1–B5 previos. Código visual corregido sin nuevos cambios. Review/UNKNOWN conserva invariantes, no simular recibo.
## B2
Originales 17729906912 ZIP SHA256 fb768abb0a5c7a62cfb64ca1344ba90373c68ad2703962ceef9ec3c0af414c46: e01 100 PASS, e02 100 PASS. 17730450264 ZIP SHA256 ee8f9fd193db39d6f5254aaf2c679be7bc2d3f523c6ea71e558dba3e4201548a: e01 200 PASS, e03 FAIL. XML originales 3 PASS/1 FAIL, source y executable source exactos. Tres PASS verificados individualmente: XML 1/0/0/0, exit 0, API35/font correcto/airplane1/wifi0, preflight y post APK app/test tamaño, hash local/device/pull, 8 PNG 1080x2340 distintos. App SHA256 18000dd2ceda6beb1843443833bfdc5b7ac6ef96dc8c25641586c3566301d1fa y test c82e0476981a558cb82461f65c75558abb190f9a1360b88c93fb9c53a589977c. Verificador 100 falla exclusivamente al comparar preinstalled con línea adicional literal device; se verificó cada log original exactamente [device, FARO_INSTALLED_APK test hash]; no modificar originales. E03 IllegalArgumentException ConversationPlanReview.kt:57 / S4ChatD13M3AComposerAndroidTest.kt:142: REJECTED exige TransactionId no nulo y receipt nulo; fixture omitió ID, nunca llegó a UI Review.
## B3
Añadir TransactionId sintético único a fixture REJECTED sin modificar contrato, expectativas ni producto. Mantener wrapper app/test robusto; redirigir grep estado ADB a /dev/null preservando state.txt, formato canónico de log. CI sólo E03 font200; conservar evidencias tres PASS del SHA anterior, app source y test e01/e02 iguales y comprobar delta de árbol antes de B7. Mantener verificador exacto, fotos, pre/post y prueba de casos negativos del harness.
## B4
Exact2 subconjunto autorizado:
- v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4ChatD13M3AComposerAndroidTest.kt
- .github/workflows/faro-v5-product-first-chat-d13-m3a-composer-android.yml
## B5
CI sólo E03 font200 con fixture válido canónico, mismas aserciones de Review, UNKNOWN, REJECTED, teclado, no Apply/decide ni persistencia, legado sin expansión; verificador final exactamente e03, XML y 3 PNG, APK pre/post, fuente exacta. Revisar delta test e01/e02 y app no afectados, reconciliar los tres PASS originales. No repetir otras pruebas. 
## B7
RED_FIX de fe8318b4751f8d8225bc2ee3220e4ee1f2af0505. Validación parcial tres casos con originales sin B7 global, e03 FAIL. No declarar PASS hasta E03. Guard D0, READY exact2 separado, preflight, B6, WAIT_CI. G15, producción, Auto/Noche OFF.
