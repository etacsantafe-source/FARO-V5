# FARO V5 · UX01-R2 · Auditoría B7 PASS acotada DEV
Fecha: 2026-12-11 (America/Argentina/Buenos_Aires).
Unidad: `S4_PRODUCT_FIRST_UX01_R2_CHAT_CONTEXTUAL_TOOLS_DEV`.
Rama: `work/s3-night-20261102`. Código y test exactos: `18a04ff1f0af49aaa3e684f73eb37c83274d5ce4`.
Estado: **B7 PASS DEV SCOPED** tras validar ZIP original, guardia y prueba instrumentada; no es aceptación global de S4 ni G15.

## B7 · Verificación independiente de originales

- [CI Android API35 del código exacto](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48787793798): SUCCESS, job `r2-contextual-chat` SUCCESS, SHA `18a04ff1f0af49aaa3e684f73eb37c83274d5ce4`. [Guardia 7 bloques del código exacto](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48787793831) SUCCESS.
- [ZIP original XML/PNG](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48787793798/artifacts/16523589310), ID `16523589310`, 455601 bytes, SHA-256 `5b0089a676b7bc0c1ae1d91eb44430a06e601319e7b11ad0dc58d04516ca85e9`. Descarga e inspección independientes del ZIP, no solo del resumen de CI.
- XML JUnit original `v5/app/build/outputs/androidTest-results/connected/productFirstDev/TEST-test(AVD) - 15-_app-.xml`, SHA-256 `4692da3b9e1ec11ab0f02ee670b3b57b3a57b1e46925e6787dd9d647d36085a0`: **8/8 PASS**, 0 failures, 0 errors, 0 skipped. Casos reales C01, C02, C03, C04, C05, C06, C07 y C08 en emulador `test(AVD) - 15`.
- `source-sha.txt` original coincide con `18a04ff1f0af49aaa3e684f73eb37c83274d5ce4`; `api.txt=35`, `font-scale.txt=2.0`, `airplane.txt=1`, `wifi.txt=0`. El workflow rechaza permiso `android.permission.INTERNET` en el APK ProductFirst; lista de permisos preservada en el ZIP. `emulator-crash.txt` original vacío.
- APK ProductFirst compilado para este SHA, SHA-256 registrado: `d2c4d664f775468650bbd503975782b76592c16be763cce9274a7b4860e4a64e` (registro incluido en el artefacto). No es un APK instalado físicamente en G15.
- Capturas Android reales distintas, 1080x2340: `chat-dark.png` `c582e9d4a195e4efb5f78e730cb82bf7383e725084e7cbf4f3503b0f65d1551b`; `chat-light.png` `802c1a3a27df6d45486e850d3c2ea010f6bdfb3cee8a1ffc2e9ed1bc6fb5dc09`; `home-dark.png` `0644fc1cfeb39456603ecdd2dbaf2da886ac9ed59fea80edfe4f03a77430ba74`; `home-light.png` `eef398cf024e6857ec04573f11027a1aa9360bb831c8c6a3938dc0c76b00b4e1`. XML y PNG hashes coinciden con sus listas internas. Inspección visual directa de chat dark/light al 200%: compositor y botón Enviar presentes, Radar sin fuentes no aparece.

## B7 · Diferencial, alcance y semántica

- El cambio de presentación en `FaroV5ActiveChatScreen.kt` es únicamente `if (!LocalFaroV5ProductVisual.current) { FaroV5RadarPanel(inChat = true) }`; en ProductFirst no se monta Radar Chat sin fuente. Inicio conserva Radar. No se modifican los mounts de recibo sintético y entrada de gasto, ni Review/UNKNOWN.
- El test C05 corregido (`18a04ff1f0af49aaa3e684f73eb37c83274d5ce4`) **comprueba** conversación previa vacía, creación exitosa que reutiliza ID sin fila nueva, después envío de mensaje local real ACCEPTED, segunda creación que exige ID/fila nuevos. No modifica Workspace para forzar un test artificial. C01/C02 Chat/Inicio; C03 gasto/avisos **con mount sintético**; C04 Review/Recovery **con puertos sintéticos**; C06 host legado vs visual ProductFirst; C07 oscuro/claro, fuente 200%, IME y capturas; C08 incertidumbre sin Apply automático.
- La serie R2 de código y pruebas se ciñó al universo autorizado de tres rutas literales: `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ActiveChatScreen.kt`, `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4UX01R2ContextualToolsAndroidTest.kt`, `.github/workflows/faro-v5-product-first-ux01-r2-contextual-tools-android.yml`. La corrección C05 toca exclusivamente la ruta de test y tuvo READY documental separado `e1ea6ab87f81d5e8be028379289c14e9d97ad261`.
- Histórico preservado: `48775908630` intento 3 registró 7/8 y C05 FAIL por una precondición incorrecta (documentado en `FARO_UX01_R2_C05_READ_ONLY_DIAGNOSIS_B1_B5_NO_READY_20261211.md`). `48787793798` verifica la reparación en origen; no se cuentan los fallos como PASS.

## Límites y conclusión

**PASS acotado ProductFirst DEV UX01-R2**, no PASS global de producto: Radar con datos desde Chat, recibos reales de Cocina en Chat, IA libre, Apply/productivo real, TalkBack hablado, G15 físico, W11, producción y Auto/Noche siguen fuera de alcance o NOT_RUN. El test de Review/Finance usa dobles sintéticos para visibilidad, no operaciones reales. P0 y R1 anteriores no se repitieron sin delta afectado. No ampliar permisos por este resultado.

Cierre de permiso: `BLOCKED` con `paths: []`, última evidencia B7 disponible para siguiente gate, writer CAS a liberar `RELEASED` época 4045 tras commit documental. El SHA final del checkpoint es el commit de este informe + puntero; verificar la guardia documental SUCCESS del SHA resultante antes de dar el cierre definitivo.
