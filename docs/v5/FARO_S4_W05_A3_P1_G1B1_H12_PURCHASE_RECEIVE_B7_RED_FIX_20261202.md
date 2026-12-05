# FARO V5 · H12 purchase/receive · RED_FIX exact1
## B7 — RED_FIX de la variante, no de Kotlin
B6 `5b62a2da92636a5880992db05bef8072a2118abb`, guardia `47007057165` SUCCESS, CI `47007058174` FAILURE: Gradle no registró ':app:testV2CoreDevUnitTest'. El build Debug sí terminó. Writer RELEASED 2728 (B6).
ZIP original Debug `15673750698` `sha256:04019042c252ffc7dce5c0474c3552485b3f26085109f6f671db8a9726ab33ba` descargado y verificado, **27/27**, sin fallo/error/skip/duplicado:
- `S4W05ManualPurchaseDevApplyHostTest`: 10/10, XML SHA256 `fa55544bd7b19d474a058a4472c1aea1b4c733534ba98c4c96eb6b5e2c492567`.
- `S4W05StockReceiveDevApplyHostTest`: 8/8, XML SHA256 `53a9a9234cd48f9827f30b99fb51915b6a991400ebefea4c421e290d25e3f1d6`.
- `S4W05StockUndoDevApplyHostTest`: 9/9, XML SHA256 `d869ee485c074e7a70fd33374ee2c70732167eeb90a33c727ed67df524b745e6`.
## B1 — Delta observado
El log del job 143914904267 demuestra que falta habilitar la variante. Ruta exacta: `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-h12-purchase-receive-lease.yml`.
## B2 — Reuso
W05-A1C4 certificado usa `-Pandroid.onlyEnableUnitTestForTheTestedBuildType=false`, Kotlin in-process y heap 3072m. V4.4 no tiene variante equivalente.
## B3 — Cambiar sólo el workflow
Usar esa configuración y ejecutar sólo FaroV5W05A1DevAcceptanceTest. No repetir los 27 Debug ni cambiar Kotlin.
## B4 — Aceptación
Preflight RED_FIX exact1; un XML original 1/1, cero fallo/error/skip; B7 final debe citar ambos SHAs y artefactos.
## B5 — GO condicional
Sólo el mismo unit_id, con guardia de este expediente y READY separado. No avanzar H13–H15 ni liberar G1B/P1 hasta sus propios gates. Sin cambios de producción, pagos, stock real, SQL16 ACTIVE ni Auto/Noche.
