# FARO V5 — W05-A2E0 SQL15 reserva/liberación continuidad DEV · B1–B5
Fecha 28/11/2026, Argentina. Repo `etacsantafe-source/FARO-V5`, rama `work/s3-night-20261102`.
**Unidad candidata** `S4_W05_A2E0_SQL15_RESERVATION_CONTINUITY_DEV`. Fuente baseline `913e65963eb250d6c0695fcf7cc9bcf6419985dd`. Alcance exclusivo DEV aislado.

**STATUS AL PUBLICAR: PREAUDIT DOCUMENTED; GUARD NOT_VERIFIED; PERMISSION NOT_READY; B6/B7 NOT_RUN.**
Esta unidad es un delta propuesto por la auditoría B5, no un nuevo permiso ni una nueva raíz funcional. Handoff B5: `docs/v5/FARO_S4_W05_A2E_B5_SQL15_RESERVATION_CONTINUITY_GAP_20261128.md` (blob `0080e4b85a095bfdf171db682fa4c952b8e7c0db`). A2E global original sigue OPEN y se reaudita al terminar el delta.

## B1 — Evidencia verificada, hipótesis y salida binaria
- A2B reserva/liberación SQL14 9/9 B7 PASS global; A2C consumo y Undo SQL15 91/91; A2D lectura SQL15 62/62, todos DEV y con sus propios CI. No repetir implementaciones, pruebas cerradas ni schemas previos. W05-A2 se cierra solo tras aceptación global A2E distinta.
- `S4W05StockReservationDevApplyHost.kt` blob `e5563ba9522f9d8c11d5931b2e760b89650912cf` en línea 42 abre `openActiveHousehold14DevForReservationHost` exclusivamente. La función `FaroV5GenerationStoreGraph.kt` blob `72a5dc9853e417b4a18886590f531c095936d278`, líneas 1037–1081, certifica solo SQL14 ACTIVE.
- `RealityStore.kt` blob `205c0b70023a56701967c1c93103c6fa8bb90455`: líneas 176–206 impiden `householdStockReservationWritableDev` en SQL15 ACTIVE; línea 960+ abre writer SQL14 y línea 989+ writer de consumo SQL15; líneas 1018+ writer Undo separado. No inventar que admitir escritor SQL14 en SQL15 está autorizado.
- `RealityHousehold15ConsumptionRowsPort.kt` blob `4af7a385640977f6e984d5a49878926b7ad60287` incluye como histórico las reservas de SQL14 en lectura SQL15, y `validate` exige secuencia global de revisiones y balance reservado/físico. `RealityHousehold15ConsumptionApplyPort.kt` blob `969b7ad48f144a4f92074d07edaeb748eba80ad3` exige consumo no reservado, `physical-reserved` suficiente.
- `HouseholdStockReservationDevAdmission.kt` blob `16d3b7bfaddcddf985ed5d47f9b522a96c01f77b` ya define Review admisión tipada RESERVE/RELEASE y restricción de cantidad/ref; reutilizar, no crear catálogo.
- El A2D2 `S4W05StockReadGlobalDevAcceptanceTest.kt` blob `daeb4c0c1697b934c9876b749ecb1cb952b8e98e` restaura eventos RELEASE pero el frame se activa con `installCompletedFixture`; NO prueba Apply de RELEASE en SQL15.
- **Brecha concreta**: no existe entre los hosts/puertos inspectados una operación DEV de RESERVE/RELEASE sobre SQL15 ACTIVE para cerrar el escenario posterior a consumo. Criterio binario: en CI aislada, reserva/libración SQL15 persisten receipts reales, balance/lectura correctos, recovery/ABA sin doble efecto; sin esa prueba no declarar B7 A2E global completo.

## B2 — Reutilizar V5/V4.4 sin duplicación
- P03 V4.4→V5 `docs/v5/FARO_S4_P03_V44_TO_V5_REUSE_DELTA_MATRIX_20261113.md` R12/R17: stock pagado ≠ comprado ≠ recibido ≠ reservado ≠ consumido, AtomicApply/receipts/Undo y recovery. Solo usar patrones, no runtime V4.4.
- Reutilizar `HouseholdStockReservationDevAdmission`, acción tipada de reserva y liberar, Review→ExplicitConfirmation→AtomicApply del host SQL14, `RealityTransactionScope` y `S4W05StockConsumptionDevApplyHost` para contratos DEV y validaciones; conservar SQLite15, FBS2v12 y cinco stores. No convertir reserva en consumo, no añadir sexta BD/owner/root/catálogo.
- **Nueva diferencia importante:** el escritor SQL14 de reserva calcula revisión sobre filas históricas SQL14; al escribir después de consumo/Undo SQL15 debe tomar **máximo de revisiones de todos los eventos** y preservar el orden temporal global del schema15. Nunca copiar el método SQL14 sin adaptación.

## B3 — Investigación externa, clasificación de alternativas
Fuentes primarias examinadas:
- SQLite `https://www.sqlite.org/isolation.html`: WAL aplica snapshot isolation, no promueve lectura stale a escritura segura (USAR el principio).
- SQLite `https://www.sqlite.org/wal.html`: lectura y escritura concurrentes exigen transacciones y verificación WAL coherentes, no abrir `immutable=1` sobre ACTIVE (USAR conceptos).
- Android `https://developer.android.com/topic/architecture/data-layer/offline-first`: base local como fuente de verdad; se ADAPTA solo el principio, no red/sync/WorkManager nuevos.
Alternativas: A) apuntar host SQL14 a SQL15 por bypass de gate: DESCARTAR (invariantes y schema/ticket). B) crear escritura separada de reservas sin `RealityTransactionScope`: DESCARTAR (doble autoridad, receipt no atómico). C) ampliar de manera acotada la autoridad SQL15 bajo `RealityStore` transaccional, con un puerto y host de reserva DEV separados del de consumo y Undo: ELEGIR condicionado a B5 y scope exacto. D) confiar solo en FBS2v12 replay para release: REFERENCIA a lectura histórica, NO prueba de Apply real.

## B4 — Delta único propuesto y rutas CANDIDATAS (NO PERMITIDAS)
Invariante final: `physical = receipts - receiptUndo - consumes + consumeUndo`, `reserved` incluye reservas activas, `available = physical - reserved`. SQL15 serializa eventos de reserva/liberación y consumo/Undo por **revisión global monótona**; bajo la misma transacción, validar ACL+principal, SKU, unidad, historial, límites y `reserved <= physical`. RELEASE no altera físico; jamás permite liberar más que saldo propio por `reservationRef`. Necesidad de registrar provenance y receipt idempotente COMMITTED por acción.
Rutas candidatas a confirmar en B5 antes de READY:
1. `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold15ReservationApplyPort.kt` (nuevo escritor/dev port; sin escrituras fuera de RealityTransactionScope).
2. `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt` (bandera/puerto admisión SQL15 independiente; no modificar SQL14 host anterior).
3. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt` (root lease/grant y sesión SQL15 exacta para reserva/release, ticket COMPLETED real).
4. `v5/app/src/main/kotlin/ar/com/faro/v5/app/S4W05StockReservation15DevApplyHost.kt` (nuevo host DEV, preferir delta mínimo de interfaz y no duplicar toda la lógica del SQL14).
5. `v5/app/src/test/kotlin/ar/com/faro/v5/app/S4W05StockReservation15DevApplyHostTest.kt` (test nuevo para release y reserve posterior a SQL15, receipts y fallos).
6. `.github/workflows/faro-v5-s4-w05-a2e0-sql15-reservation.yml` (B6 CI/API35 si corresponde; evidencia original XML).
**Advertencia:** estas rutas son candidatas para revisión de dependencias en implementación; si hay que tocar contratos/código adicional o fichero YAML ya existente, **STOP, corregir B1–B5 y emitir permiso independiente con conjunto de rutas completo.** No autorizar por wildcard.

Secuencia pretendida: compra10, recepción7, saldo3 pendiente, SQL14 reserva2 con receipt; SQL15 cutover auténtico; consumo1 NO reservado con receipt; Undo consumo1 con receipt; SQL15 RELEASE reserva2 con receipt; reabrir y leer físico7/reservado0/disponible7/pendiente3, restaurar FBS2v12 y repetir lectura sin crear dobles eventos. Además SQL15 RESERVE nuevo tras cutover y release correspondiente para demostrar continuidad. A2E global usará estos resultados como predecesor, pero hará CI y prueba integrada propias.

## B5 — Auditoría adversarial previa y NO-GO
- Confirmar primero que `RealityHousehold15ConsumptionRowsPort.validate` acepta reserva/release intercaladas por revisión global (no violar el orden y no usar `captureConnection` SQL14 que exige schema14); evaluar necesidad de adaptar validador/índices y **no** cambiar schema FBS2v12 por inercia.
- Revisar colisiones de revision, intentKey y eventId entre purchase/receipt/compensation/reservation/consume/undo, separación por principal/SKU+unidad, WAL snapshot y ledger monotónico. Probar RELEASE posterior a Undo, y posterior a consumo sin Undo solo si queda margen; negar release excesivo.
- Garantizar un solo `MaterialWriteGate`, `RealityTransactionScope`, exclusive root lease, `activeGeneration`+fingerprint+hostEpoch+foreground+grant. Deny en ABA, pointer stale, root ocupado, sin consentimiento, review no aprobada, doble tap, crash/UNKNOWN y retry. No permitir que el nuevo puerto le conceda `stock.consume` o `undo.execute` por herencia.
- Fuera: V2 productiva, stock real, pagos, Cocina A3, Auto/Noche, nuevas APIs, Internet/egress, G15 físico y cualquier cambio main/V4.4/S2.
- Antes de **cualquier B6**: guard documental SUCCESS del SHA exacto de esta preauditoría; `FARO_PROTOCOL_WORK_PERMIT.json` READY **separado** para la unidad y 6 rutas exactas o delta corregido, B1–B5 VERIFIED con path+blob SHA+marcadores, B6 READY_TO_IMPLEMENT y B7 PENDING_FINAL_AUDIT; guard de permiso SUCCESS, preflight local del HEAD y writer CAS. Anterior A2D2 `last_code_review` PASS debe permanecer.
- B7 sólo si CI propia exacta SUCCESS, XML originales sin fallos/skips, regresiones SQL14/SQL15, backup, pruebas de idempotencia e integridad de autoría/ACL; consume permiso a BLOCKED, guardar checkpoint, liberar writer y verificar guardia final. A2E global sigue OPEN hasta su propio B7.

## Salida documental / checkpoint
Este pretrabajo no crea un host ni modifica esquema ni prueba G15. **B1–B5 documentados pero no certificados por guardia.** No heredar permiso A2D2 ni anticipar B6. Próxima tarea verificable: confirmar guardias del checkpoint anterior y del presente SHA, barrido de seis rutas candidatas, permiso propio READY si pasa todo, y recién después B6/B7.
