# Producto Primero · G5A · B7 PASS acotado DEV

## B7
Unidad `S4_PRODUCT_FIRST_F2_G5A_OFFLINE_JOURNEY_DEV`, exclusivamente test/CI, sin modificación del código de aplicación. SHA ejecutado `ac0b307b7d76e615b16a063b32cdd484de8c9fb6`; CI Android API35 [48452790893](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48452790893) SUCCESS; guardia de código [48452790907](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48452790907) SUCCESS. El diff desde P0-04C2 sólo añade documentación y las dos rutas de test/CI autorizadas. No reabre certificaciones previas.

[ZIP original 16358053290](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48452790893/artifacts/16358053290) descargado, SHA-256 comparado con metadatos de GitHub: `4d040fec6539e94d4b96e5c3940305e04294741e75363382813c9106633f951c`. Se verificaron dos XML originales, un caso por fase, sin fallos, errores ni omitidos:

- `offlineChatRadarFinanceAppliesOneSyntheticBudget`: PASS, SHA-256 `6f26a71c50f6f77fc6169b9af72596e2a65554d3165bef0dc43ab77fa1a4d4b3`.
- `freshProcessReopensSameChatAndOriginalReceiptWithoutApply`: PASS, SHA-256 `2cc47ef11d49cfc18c8f2a6926cced682c48f91e52f500fdf33cd8571011d103`.

Emulador API35, modo avión, Wi-Fi apagado, fuente 200 %. `source-sha.txt` coincide con el HEAD ejecutado; `package.txt` identifica `ar.com.faro.alpha.productfirstdev`, versión 66 `5.0.0-dev-productfirstdev`, launcher ProductFirst DEV; `permissions.txt` no declara INTERNET. SHA-256 de APK registrado en el build (APK binaria no incluida en este ZIP): `0092ff2b1336e6f60a2567a67030ba1b73df991efdb80d1d80c547d8e3f0d62e`.

La fase 1 recorrió Chat → Inicio/Radar de Objetivos → Finanzas, mostró Finance y aplicó un presupuesto sintético tras Review/confirmación. La fase 2 reabrió el Chat por su mensaje, no por el título duplicable, y recuperó el mismo recibo sin repetir Apply. `force-stop.txt` registra ausencia del proceso sin borrar datos; mismo firstInstallTime y PIDs diferentes 3855 → 4187. `instrumentation-log.txt` y `receipt-evidence.txt` coinciden en ambos PIDs, mismo Chat y mismo recibo. Sin crash de emulador registrado.

Los intentos 48449494111 y 48451115032 quedan registrados como fallidos (navegación del harness y selección por título ambiguo, respectivamente), no se sustituyen sus originales. Las correcciones tocaron solo test/CI.

Resultado **B7 PASS TEST_ONLY 2/2**, no G5 global, no P0 completo. Sin operaciones reales, sin producción, sin W11 ni G15. Permiso consumido/BLOCKED con cero rutas. Próximo: READ_ONLY: P0-04D1 synthetic zero-opening account design and exact routes; expense/income, transfer and G5 final remain open. G6/G15 human-only.
