# FARO Cocina M4C1 — B7 PASS SCOPED DEV — 2026-12-22

## B7
CLOSED_SCOPED_DEV — S4_PRODUCT_FIRST_COCINA_M4C1_SUPPLY_FORECAST_DEV. Proyección de abastecimiento/faltantes del corte autenticado, sin compra, pago ni handoff SmartCompra. Exact6 fuente e9298c3dbbe61c10a6b98bceb71e63ba7cd12fac; RED_FIX exact2 d34a3ce493ccd948a83e0fdc798d0fc62c2668e4 (árbol f9bcfa718f71f5011a0a4ea3eba1f65362b7cc65), READY d8eb496ceff4329833f5dc6ffe2c7c935f0c06ad, WAIT 32d3cbd9d3666ebd4dc0056de903741a7483a74d. Diferencial exacto entre fuentes: sólo dos rutas funcionales cambiadas (test S4KitchenM4CSupplyAndroidTest.kt y su workflow), además de documentación. Sin cambio de código productivo ni fixtures. Finanzas, Inicio y diseño aprobado congelados.

### CI y pruebas únicas
- CI original 51051227096 intento 1 FAILURE; reutilizar la auditoría original documentada en FARO_COCINA_M4C1_ORACLE_NAV_RED_FIX_EXACT2_20261222.md y FARO_COCINA_M4C1_ORACLE_NAV_RED_FIX_EXACT2_WAIT_CI_20261222.md: 111 JVM (10 generation, 101 surface), 7 negativas (4 sin Cocina + 3 read-only), 26 Android en seis lanes y s02 supply 200; **145/148 PASS** previamente verificados. No repetir ni sumar el s01 200 FALLIDO y el supply100 NOT_RUN histórico. Los seis verificadores pasaron con expectativa corregida de suites; fuente de producto idéntica por comparación GitHub.
- CI recuperación [51091512239](https://github.com/etacsantafe-source/FARO-V5/actions/runs/51091512239) intento 1: SUCCESS exacto d34a3ce493ccd948a83e0fdc798d0fc62c2668e4. Build y dos connected supply jobs SUCCESS, negative job SKIPPED por diseño recovery (sus 7 pruebas originales ya verificadas). Descarga independiente de los cuatro ZIP originales; SHA-256 coincide con API, CRC 4/4, 17 hashes manifest cotejados, fuente/fixture read+MENU y pareja APK coincidentes entre ZIP, bytes reales del app/test APK extraídos del tar. Dos XML originales nominales: escala 100 s01ReadSupplyUsesVerifiedCutAndRevokesOnNavigationAndRecreation y s02MenuCancellationRefreshesOnlyAfterCanonicalReceipt (2/2); escala 200 s01 (1/1). 0 fallos, errores, skip; exit code 0 ambos. Preflight PASS, airplane 1 WiFi 0, escala 1.0/2.0, APK device/local/pull/expected iguales pre/post. 7 PNG de 1080x2340 funcionales (5+2) con SHA verificadas, más 2 de preflight; se conservan originales s02 200 y lanes previos.
- **148/148 PASS únicos = 145 previos + 3 de recuperación**. 111 JVM + 37 Android; no nueva CI funcional. Guardias READY 51061403117, código 51091512208 y WAIT 51091835073 SUCCESS. Permiso consumido BLOCKED, cero rutas.

### Recuperación: originales verificados por descarga directa
| Artefacto ID | SHA-256 ZIP | Alcance |
|---|---|---|
| 17560804160 | a3c610874b3c0be4d6a83c0f9bc6d3e14ce8e5767b2c9fc671fc31c295d7762f | faro-cocina-m4c1-connected-supply-originals-1.0-1 |
| 17561527747 | 2422992927b09015d9112e92183fb505826768c075a2f1f0295aef5b7edbceb0 | faro-cocina-m4c1-connected-supply-originals-2.0-1 |
| 17561184208 | f35c5634ea4c29a2b330c2626ef014e64eb0e50216d7c07c9299105e8dd4acf4 | faro-cocina-m4c1-build-originals-1 |
| 17559914615 | 349da3bc8050804b7af51c2282c7771a6c33b52c729832a1f784f43c81e918c1 | faro-cocina-m4c1-positive-51091512239-1-d34a3ce493ccd948a83e0fdc798d0fc62c2668e4 |

APK positivos verificados (bytes, no sólo manifest):
- app 71227403 bytes: da7586056e90b9a222c5e32cf8dfe23106a91b36a8bfa81ea266a0f3c0872ab8.
- instrumentación 4280329 bytes: 3331cf91457649a8d0015e1b09ecdb7c71f575d240ac856b9318d89debf205a9.

### Evidencia anterior retenida (ver auditoría y WAIT exact2)
- 17545965280 e0b83e33e46ed4641b6b61eaef31309df4be948a537381bb2b577e12a1243458 faro-cocina-m4c1-connected-supply-originals-2.0-1
- 17545322075 53d37de4e3cebc0ba669cba2c4682ca9814c407214c0f364fe200778be5e0bef faro-cocina-m4c1-negative-originals-1
- 17545305901 f279d7f3250087537a67eee581bde1b551f7e5d4b908b8894088e5f0123f72bf faro-cocina-m4c1-read-only-originals-1
- 17545111650 153f75ad95895972164b0bd8afe738d5cf58d11a40e132e1329b308936017c44 faro-cocina-m4c1-connected-food-originals-2.0-1
- 17544928598 84e8bc865817edd958ae92980f6f8c07975fcaf3cb5ffc99fa52812ed84837dd faro-cocina-m4c1-connected-read-originals-2.0-1
- 17544881921 d155cb350392eff85a268dd6738b3114b901a36c772e294313d5f675f3cc6ee6 faro-cocina-m4c1-connected-recipe-prep-originals-2.0-1
- 17544587075 0fdaa4b9269e9e82a503979accf77cce011b6f27069dc3cbb224fc96c4241f0a faro-cocina-m4c1-connected-read-originals-1.0-1
- 17544577463 c9d500e66de17920ddd4cccb7d73f3de6bea38cb7fcc297e2974692a20872db5 faro-cocina-m4c1-connected-food-originals-1.0-1
- 17544477391 afe21654b7c9494b2a970a058cbc8a62a68263b8f907f129b7600f342481448a faro-cocina-m4c1-connected-recipe-prep-originals-1.0-1
- 17543777803 09ba7803b6be00b83aa847dce5a70a410d15f9ec6091b05ec252ba9b4cf78d4e faro-cocina-m4c1-build-originals-1
- 17542904819 7a7fa5763883fb71fa7142aeb1210295cc040f7d8233cc3722d0033c7ec82ed4 faro-cocina-m4c1-connected-supply-originals-1.0-1

### Continuidad
Cierre M4C1 acotado DEV; M4C2 handoff SmartCompra sigue READ_ONLY, requiere preauditoría diferencial y autorización/READY propios. M5/M6 OPEN. Sin G15, datos reales, producción, V2/SQL16 productivos, pago, stock real, Auto/Noche ni ampliación de autoridad. No tocar main/V4.4. Se incorpora en el mismo checkpoint documental el protocolo de producción económica acordado, sin sustituir controles. Guard final del checkpoint por verificar después del push; writer RELEASED esperado epoch 4543 tras CAS. No declarar guard final sin leer resultado.
