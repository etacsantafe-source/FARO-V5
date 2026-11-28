# FARO V5 — W05-A2E aceptación global DEV · delta B1–B5 post A2E0 B7
Fecha 2026-11-28 (Argentina). Unidad **`S4_W05_A2E_GLOBAL_INVENTORY_DEV_ACCEPTANCE`**.
Repositorio `etacsantafe-source/FARO-V5` / rama `work/s3-night-20261102`.
Baseline evidencia `7be5f213d4109ebd77498b9037b8f0f4a3d6e110`.
**ESTADO: B1–B5 complementados, no B6 ni B7 A2E, NO permiso READY hasta guardia independiente.**

## B1 — Evidencia acumulada SIN repetir lo certificado
- Preauditoría A2E ORIGINAL completa `docs/v5/FARO_S4_W05_A2E_GLOBAL_INVENTORY_DEV_ACCEPTANCE_B1_B5_20261128.md`, blob `e0bfcb0609478eb0db7b86ffb701be1f8f892233`; guardia documental original **46158762294 SUCCESS**, checkpoint **46158827824 SUCCESS**. Conserva la decisión A2E exact2; esta nota actualiza el único hueco descubierto luego.
- Hallazgo SQL15 reserve/release del B5 posterior `docs/v5/FARO_S4_W05_A2E_B5_SQL15_RESERVATION_CONTINUITY_GAP_20261128.md` (blob `0080e4b85a095bfdf171db682fa4c952b8e7c0db`): no certificar un RELEASE inyectado como sustituto de Apply real.
- **Hueco cerrado en DEV** por A2E0 independiente: `docs/v5/FARO_S4_W05_A2E0_B7_PASS_SQL15_RESERVATION_20261128.md` blob `df9158ff27cb13825269e8fe5e2fefc8f6f145b7`; función final `96428c435787d2423b670c6dab36b370397e1a76`, CI **46181129281 SUCCESS**, 19/19 XML originales, artefacto 15277189720, APK `7ecb795e84bf27c827544301653215ce6c1e0c0316cf4196d87b935b62291b2f`; guardia código **46181129320 SUCCESS**. Permiso A2E0 BLOCKED consumido; checkpoint `7be5f213d4109ebd77498b9037b8f0f4a3d6e110` y guardia final **46181678913 SUCCESS**, writer RELEASED epoch 2233 antes de esta preauditoría.
- A2A/B/C/D siguen certificados; A2B 9/9; A2C 91/91; A2D 5/5, 62/62 XML. **No sumar pruebas de unidades anteriores como XML A2E.** Real G15 NOT_RUN.
- Código existente de lectura `S4W05StockReadGlobalDevAcceptanceTest.kt` blob `daeb4c0c1697b934c9876b749ecb1cb952b8e98e` utiliza `installCompletedFixture` y testea frames; no reemplaza un cutover auténtico. El test A2E0 `S4W05StockReservation15DevApplyHostTest.kt` blob `ea35fcb34f934a1091e319189129f0af1a1767f0` sí hace `authorize/start` real SQL14→SQL15 y operaciones DEV con receips. Su `fixture()` y `prepareSelection()` son privados: el test nuevo exact2 deberá construir el setup propio sin importar privados.
- Diferencia pendiente: ninguna prueba existente todavía concatena **compra10/recepción7/pendiente3/reserva2/consumo1/Undo1/release2→UI** con receipts efectivos sobre una misma generación cutover real. Ese es el requisito binario global.

## B2 — Reutilización y contraste, NO reimplementación
- Matriz V4.4→V5 R12 stock y R17 AtomicApply de P03 (citada en preauditoría original) son patrones; NO copiar V4.4 ni tocar S2/main.
- Reutilizar la infraestructura de fixture SQL14→SQL15 de `S4W05StockReservation15DevApplyHostTest` y las pruebas de consumo/Undo `S4W05StockConsumptionUndoDevApplyHostTest.kt` (blob `ffd5363bc07e179f972047b3adace53786e046cf`), `S4W05StockReadDevBinding.kt` blob `1a85b6fa942424e653c6dc0485edb551d0567a16`, cinco stores, FBS2v12 y dueños SQLite existentes. Se admite duplicar **solo** el fixture indispensable en el nuevo test, ya que las funciones test son privadas y cambiar test anterior sería una séptima ruta fuera de scope.
- Distinguir `purchase=10` (no suma físico), `receipt=7` (physical7), `pending=3`, `reserve2` (reserved2), `consume1` no reservado (physical6), `undo1` (physical7), `release2` (reserved0, available7). Sin pago. No confundir recuperación de receipt con reejecución.

## B3 — Investigación / alternativas relevantes
Fuentes de mecanismo originales validadas por la preauditoría previa (sin nuevas dependencias):
- SQLite WAL snapshot/isolation: `https://www.sqlite.org/wal.html`, `https://www.sqlite.org/isolation.html`. Prohibido usar `immutable=1` en ACTIVE; captura sealed sólo en STAGED.
- Gradle JUnit XML `https://docs.gradle.org/current/userguide/java_testing.html`: usar XML original de RUN EXACTO y testclass+testname únicos; no contar una sumatoria histórica.
- AndroidX test `https://developer.android.com/training/testing/instrumented-tests/androidx-test-libraries/runner`: emulador API35/font200 **si se usa la instrumentación existente**, sin afirmar G15.
Alternativa A: usar los cinco frames A2D2 como global PASS → DESCARTAR (ticket fixture). Alternativa B: integrar corte real y hosts, reporter y UI dentro **un** test global nuevo, con workflow propio → ELEGIR. Alternativa C: ampliar permisos a seis u ocho rutas sin necesidad → DESCARTAR. Un solo test grande con casos negativos dirigidos y workflow de regresiones same-SHA.

## B4 — Diseño exact2 listo para B6, sin permisos productivos
**Rutas candidatas exactas, conservadas de A2E original:**
1. `v5/app/src/test/kotlin/ar/com/faro/v5/app/S4W05InventoryGlobalDevAcceptanceTest.kt` — nuevo test de aceptación que:
   * prepara snapshot auténtico compra manual10 y **UNA** recepción real7, sin compensación que falsee el pendiente3; migraciones reales SQL12/13/14/15 (si usa fixture solo para datos, distinguir explícitamente del cutover real), `authorize/start` de cada generación, ticket COMPLETED genuino;
   * en SQL14 efectúa RESERVE2 mediante Review→Approve→AtomicApply, o confirma que ese compromiso está en el snapshot autenticado antes del cutover; jamás inyectar ticket COMPLETED;
   * tras SQL14→SQL15 ejecuta consumo1 **no reservado**, Undo1 compensatorio y RELEASE2 usando `S4W05StockReservation15DevApplyHost`, cada acto con su review, confirmación humana simulada en test y receipt COMMITTED; los 4 hosts no se comparten root lease simultáneamente;
   * después de cada paso lee `FaroV5Household15DevStockReadHost` / `S4W05StockReadDevBinding.afterForegroundClick`, compara estado+historial y pendiente, reabre, comprueba sumas, grant/ACL revocation, ABA, idempotencia y rechazo de oversubscription. Ante crash/UNKNOWN solo reconciliar COMMITTED sin aplicar de nuevo; las pruebas particulares de recovery ya existen y se reejecutan.
   * oráculo de unidades `UNIT`, principal `local-human`, SKU idéntico; estados missing/denied/unknown **Hidden**, no cero falso. Evitar aserciones sin verificar en API.
2. `.github/workflows/faro-v5-s4-w05-a2e-global-inventory-acceptance.yml` — nuevo workflow independiente, enforcement exact2 del padre y su permiso, Java21 + Android build, nueva clase global y regresiones same SHA de compra/recibo/Undo/SQL14/15/read, captura XML originales y APK aislada checksum/manifest. Preferir la suite Android API35 fuente 200% ya disponible sin crear otra ruta; no declarar prueba física G15. Fallos y skips =0, conjunto de testclass/casos esperado exacto; artifact ZIP digest, guardia código y B7 por separado.
**NO modificar** otras rutas; sin cambio productivo del catálogo, schema16, Store, Graph, UI shipping ni FBS2. Si el oráculo necesita otra ruta, STOP, auditar B5 delta + guardia + nuevo permiso antes de escribir.

## B5 — Guardia adversarial y aceptación binaria
- Confirmar que `physical=receipts-compensations-consumes+consumeUndo`, `available=physical-reserved` y `pending=manualPurchase-receipts`. Desde 10/7/3, los estados esperados son:
  | Etapa | Físico | Reservado | Disponible | Pendiente |
  |---|---:|---:|---:|---:|
  | Compra manual 10 | 0 | 0 | 0 | 10 |
  | Recepción 7 | 7 | 0 | 7 | 3 |
  | Reserva 2 | 7 | 2 | 5 | 3 |
  | Consumo 1 no reservado | 6 | 2 | 4 | 3 |
  | Undo de consumo 1 | 7 | 2 | 5 | 3 |
  | Liberación 2 | 7 | 0 | 7 | 3 |
- Operación `stock.release` SQL15 DEV ya se certificó en A2E0 pero **la global debe invocarla de verdad**. Antes de consumo reservar2, luego consumir sólo el disponible; negar consumo con `reservationRef != null` no soportado, oversubscription, release mayor al origen, principal distinto, SKU/UNIT cruzados y doble tap.
- `Workspace` y `Reality` separados en cinco owners; un único root lease, writer CAS en GitHub, epoch/pointer ABA/recovery y evidencia `COMMITTED` real. ALLOW no implica Apply ni pago: solo Review→Confirm. `EMPTY_CONFIRMED` no es `UNAVAILABLE`.
- B6 gate: esta nota y preauditoría original guardias **SUCCESS** sobre SHA exactos; `docs/v5/FARO_PROTOCOL_WORK_PERMIT.json` READY independiente para `S4_W05_A2E_GLOBAL_INVENTORY_DEV_ACCEPTANCE`, 2 rutas exactas y `last_code_review` A2E0 PASS con evidencia B7, permit guard SUCCESS; preflight parent, writer HELD solo durante escritura, release durante CI.
- B7: aprobación sólo con CI propia SUCCESS, guardia código SUCCESS, JUnit XML originales sin failures/errors/skips ni casos duplicados, APK aislada auténtica y checks de manifest, estado negativo/recovery y documentación de G15 NOT_RUN. Luego permiso BLOCKED y checkpoint **A2 CLOSED DEV** si procede; writer RELEASED y guardia final SUCCESS.
- V2 productiva, stock real, pagos, Auto/Noche, egress/cloud y API paga OFF. main/V4.4/S2 intactos.

**Salida:** se cerró el hueco SQL15 de A2E sin repetir unidades; el diseño global sigue exact2 y ahora requiere su permiso separado. No se emitió PASS de B6/B7 A2E.
