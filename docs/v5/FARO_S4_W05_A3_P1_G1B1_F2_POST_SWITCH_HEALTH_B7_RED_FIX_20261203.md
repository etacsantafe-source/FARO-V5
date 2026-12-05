# FARO V5 · F2 post-switch aislado · verificación original y corrección acotada

Unidad `S4_W05_A3_P1_G1B1_F2_POST_SWITCH_READ_HEALTH_LEASE_API35_DEV`; B6 `04e9996169be4fb47fcc05dfe99f7b4c9568d1db`, READY exact4 `e5d9d82837af6f9cef28c61b80c416826ad4bc88` guard 47019093503 SUCCESS; guard de B6 47019496556 SUCCESS. El writer se liberó antes de CI, epoch 2764.

## B7 — RED_FIX de auditoría, no de las pruebas originales
CI 47019496726 SUCCESS: 14/14 JVM en job 143957330542, 6/6 emulador Android API35 en job 143957330158. ZIP originales descargados, integridad comprobada contra el digest de Actions, XML sin failures, errors, skipped o casos duplicados.
- JVM, artefacto 15678800888, SHA256 ZIP `cc32c8c11bfc78c918da1f70cecc011fd01b736205337ada033deca397227e3f`; XML 3 casos `453c57be7aa07e0fe6d3e63586ce1e6bc30fc335747b5814874caf6c7b26067e`; XML 11 casos `ed7f44c02b2f1f96e100742309ae7ffec44f91ab1515dd1ed5e73456c13f65db`.
- Android, artefacto 15678851394, SHA256 ZIP `8bf329efe7c4fa68c4551b91bd513bf3571b52e25b72af99a9507ae463ac69b2`; XML 6 casos `2dd9f6e8a8969c3bdc7dd85c07e8f6dfd65589f62edc3d05bd6aa49b431606db` y adb SDK 35; el caso de competencia más reapertura pasó. No se probó este defecto por inyección.

## B1 — Defecto diferencial
B5 exigía conservar el root lease si un cierre parcial es incierto. F2 al fallar verifica `terminalDevClose`, que busca `StoreCloseUnverified` en causa/suppressed. Sin embargo, `openStores` y `openValidatedV2Internal` al fallar suprimen cierres parciales con `suppressResourceClose`. El close de una conexión ya retornada (p.ej. RealityStore o Workspace) puede lanzar una excepción cruda sin ese tipo; F2 tomaría el camino de liberación de lease. No corresponde declarar PASS sólo por 20/20.

## B2 — Reutilizar, no cambiar contratos ajenos
Usar `StoreCloseUnverified` y la cuarentena existente F2; no inferir incertidumbre de cualquier excepción suprimida ajena a cleanup. V4.4 no dirige este host. No cambiar selectores shipping/Plan8/Core ya certificados.

## B3 — Corrección
Crear un punto de entrada F2 diagnóstico con flag interno de cleanup verificado de aperturas parciales. En los catches pertinentes envolver una falla de close al invocar cada recurso de SQLite como `StoreCloseUnverified` reteniéndolo, conservar error primario con suppressed, y seguir intentando cerrar los demás recursos en orden inverso. Reutilizar el clasificador existente de F2 y mantener los otros callers sin opt-in. No simular que abrir fail o sí mismo impide todos los riesgos ni reemplazar la exclusión OS. El camino de cierre normal/éxito no cambia.

## B4 — exact5 candidato y CI
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5DevPartialCloseFailureTest.kt`
- `v5/app/src/main/kotlin/ar/com/faro/v5/app/FaroV5V2RecoveryRuntimeHealthOwner.kt`
- `v5/app/src/test/kotlin/ar/com/faro/v5/app/FaroV5V2RecoveryRuntimeHealthOwnerT2Test.kt`
- `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-f2-health-lease-api35.yml`

Añadir original JVM: (1) falla cruda de close se tipa/retiene y no sustituye la causa primaria, un cierre exitoso no agrega fallo; (2) owner con partial-open tipado/suprimido queda BLOCKED, mantiene pointer/journal y excluye un segundo root owner, sin nuevo opener. Sólo casos nuevos y repetir los dos Android F2 que tocan el opener canonical, conservando evidencia original de los demás. Probar exact5 bajo el mismo ID.

## B5 — GO únicamente condicional para corregir
READY independiente después de nueva guardia, con scope exact5. No PASS de esta unidad antes de las regresiones correspondientes. No ampliar Apply, SQL16 ACTIVE, V2 productiva, pagos, stock real ni Auto/Noche, ni avanzar G2–G5. No cambiar main/V4.4.
