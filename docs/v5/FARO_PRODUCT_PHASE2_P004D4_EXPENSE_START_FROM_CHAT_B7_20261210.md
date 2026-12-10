# Producto Primero · P0-04D4 · B7 PASS acotado DEV

## B7
Unidad `S4_PRODUCT_FIRST_F2_P004D4_EXPENSE_START_FROM_CHAT_DEV`. B6 funcional `f2cee834b5c53b2eeea434ef1518502462525efa`; SHA exacto de prueba `52dc5880b26e111d008ce243f55c5bce6ee8d470`. [CI 48571842480](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48571842480) SUCCESS; [guardia 48571842445](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48571842445) SUCCESS.
[ZIP original 16418187174](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48571842480/artifacts/16418187174) descargado y verificado contra SHA/metadata: `1af904192adbfbdca4ac871df229c3c5fb9c4d68df7766ff7d0e8e23fd477e58`. Android API35, fuente 200 %, modo avión, Wi‑Fi apagado; APK `538ff0d5d7b06b23f718d9d7c16b6c1a0911e325f7523bbc32be8799f064af78`, launcher `ar.com.faro.alpha.productfirstdev` sin INTERNET.

Dos casos originales, sin fallos, errores ni omitidos:
- `phase1/TEST-test(AVD) - 15-_app-.xml`: `63963fd1c985ebe03c297365ff6c08673eb2e7ad11099eeb753c1558820b8758`.
- `phase2/TEST-test(AVD) - 15-_app-.xml`: `445fa62220eb99f5d11be0f4878c12c809945ae7157cb28ba19491730b5d1c4e`.

Desde el Chat activo y por gesto nuevo se creó únicamente PENDING para el gasto ficticio exacto ARS 12,34. Montaje y rotación sin toque no enrolaron el fixture. Cambió la revisión del Chat y se exigió otro toque sin crear Review ni abrir la raíz. El doble toque no duplicó Review. Finanzas conservó el mismo reviewId y fingerprint, con raíz sellada intacta incluso tras confirmar la Review. Sólo su gesto Apply produjo un único COMMITTED y recibo auténtico; el mismo Chat y recibo se observaron en la misma instalación tras force-stop, PID 3449 → 3773, sin nuevo Apply. Un Chat distinto no heredó el recibo. No se modificaron el motor ni las autoridades certificadas.
Primera CI 48560360014: NexusLauncher quedó con foco y top-resumed en el emulador; APK compilada, sin Apply, fase 2 NOT_RUN. Se corrigió sólo el arnés de primer plano y su diagnóstico. Originales conservados.
CI 48563371673: el control sí apareció antes de rotar; la espera falló tras dos orientaciones seguidas. Se serializaron las rotaciones sin cambiar la app. Originales conservados.
CI 48565996814: rotación real pasó, pero el test buscaba el menú de retrato en layout apaisado con drawer permanente. Se ajustó sólo ese oráculo, manteniendo nuevo Activity, foco, editor, Chat canónico y CTA.
CI 48568840396: log original verifica las dos rotaciones y el Chat original; el test falló después por identificar el Chat con un título fijo. Se cambió el oráculo a identidad canónica y marcador.

Permiso consumido/BLOCKED, cero rutas. Writer RELEASED esperado 3921, confirmar en remoto y guardia final de checkpoint. P0F-W01 certificado sólo en DEV. P0 sigue abierto: delimitar G5 global y la prueba de revocación con foco real ProductFirst, además de las brechas de producto aún sin alcance certificado. No Moto G15, W11, producción, dinero real, stock ni Auto/Noche.
