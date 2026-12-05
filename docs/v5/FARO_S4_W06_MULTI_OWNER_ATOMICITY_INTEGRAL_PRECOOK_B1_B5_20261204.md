# FARO V5 — W06 · Atomicidad real Household + Finance · preparación integral B1–B5

Fecha: 2026-12-04 (Argentina). Unidad documental `S4_W06_MULTI_OWNER_ATOMICITY_INTEGRAL_PRECOOK_READ_ONLY`. **Estado: PREAUDITED, READ_ONLY, B6 NOT_RUN, B7 NOT_RUN, permiso funcional NO READY.** Baseline de consulta `a18fb9729bcf1e5236083894a7584aeb28ffdb5f`, W05 cerrado DEV; la auditoría dirigida W05 H1–H4 es un trabajo independiente: W06 no debe empezar a modificar código hasta su B7 y guardia final, o tratarla como dependencia STOP. S4 W05 A3D 24/24 XML originales, guardia 47263721377 SUCCESS, APK DEV; G15 físico NOT_RUN.

## B1 — Evidencia verificable y brecha exacta

- Plan S4 P08 vigente como antecedente: `docs/v5/FARO_S4_P08_W00_W11_B1_B5_20261115.md`, sección W06 (blob `b94b3b565e0050fe8a18ab692ada3400921e9b5b`), **preparación histórica**, no funcionalidad. P07: `docs/v5/FARO_S4_P07_B7_FINAL_20261113.md` (blob `94681281934c90ebb1b78a7a330fdcc54370780d`), opción A aprobada *como contrato de producto*: una confirmación humana, autoridades independientes Household y Finance, **un único COMMITTED con rollback total**. P7T01–03, P7T19–20 y PX07–10/PX15–16 diseñados, no certificados W06.
- `v5/kernel/apply/src/main/kotlin/ar/com/faro/v5/kernel/apply/ApplyTransactionExecutor.kt` @`854f9f4ac4dae53e3892db8b3312e6befc65884d`: ya admite varios `ApplyPlanNode` dentro de **una** `AtomicApplyTransactionPort.run`, `authorization` por nodo y `ApplyTransactionFinalCommitGate` dentro de transacción antes de SQL COMMIT. Su comentario exige serialización host-level de revocaciones; la interfaz sola NO otorga autorización.
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt` @`6297f6976edfc377978ebb7bd5a3d48bd2946f60`: integra puertos de Finance y Household; verificar el esquema/generación REAL seleccionado antes de asegurar que ambos efectos transaccionan en la MISMA SQLite y bajo el MISMO `RealityTransactionScope`. No presumir que SQL16 DEV y grant Finance9 ACTIVE son compatibles.
- `v5/app/src/main/kotlin/ar/com/faro/v5/app/S4W01B2D1ActiveFinanceApplyHost.kt` @`99f63b63d0f6dce64b2bef2bd9579dce41d4a677`: usa `financeNode(...).singleOrNull()` y un grant `RealityFinance9ActiveDevGrant` consumido dentro de final COMMIT para **un nodo Finance**, no para W06 compuesto.
- `v5/app/src/main/kotlin/ar/com/faro/v5/app/S4W05ManualPurchaseDevApplyHost.kt` @`76d9ee0fdecb4a3f254b1669895d033ee62198c8`: Review/Apply Household N-036 de **un nodo**, no host compuesto.
- `v5/app/src/main/kotlin/ar/com/faro/v5/app/S4W00D2CompositeApprovedReviewScope.kt` @`210d2c7b7d92ed7bea14b6f251ad1a008455381c`: lector compuesto para Reminder/MonthlyPlan, **READ_ONLY, explícitamente sin autoridad de COMMIT**, jamás reutilizarlo como grant de dinero/compras.
- `v5/owner/finance/src/main/kotlin/ar/com/faro/v5/owner/finance/api/FinanceEntryRecordBinding.kt` @`0ab0769372591f1484c742f1fd3f45c50d1d3a8d`; `v5/owner/household/src/main/kotlin/ar/com/faro/v5/owner/household/api/HouseholdManualPurchaseReview.kt` @`594088bb1ec8c709bd2e7f06d05b2b54fa5e59a9`: candidatos a dos nodos auténticos, sujetos a confirmar admisión, contratos, compatibilidad de generación y permisos actuales.
- `docs/v5/FARO_S4_W01_C0_FINANCE_TRANSFER_ATOMIC_B7_PASS_20261118.md`: Finance transfer 5/5 entre dos asientos **del mismo owner Finance**, NO evidencia de atomicidad entre owners. A3D W05 tampoco prueba un gasto Finance compuesto.
- Estado de W05 al inicio: writer remoto RELEASED, permiso BLOCKED al cerrar Dot; el hardening H1–H4 tiene su propio permiso TEST_ONLY. W06 no hereda ninguno. Ningún pago, cuota bancaria ni operación en datos del usuario está autorizado.

## B2 — Reutilización V4.4 / V5 y fronteras de ownership

V4.4 aporta lecciones sobre atomicidad/recibo/Undo/recovery, no componentes a copiar. V5 ya posee `PreparedPlan` canónico/fingerprint, `ApplyTransactionExecutor`, `RealityStore.run`, PREPARED/COMMITTED/receipt, journal e idempotencia. Household decide intención comercial, precio y cantidad; Finance decide cuenta, moneda y mutación contable. Una sola Review visible al humano **no** fusiona grants ni autoridades; mantener independencia para admitir y volver a validar cada nodo. Compra ≠ recepción ≠ consumo; decisión de pago ≠ transferencia bancaria, cuotas futuras ≠ gasto actual; estimados ≠ REAL. Evidence nunca entra a Reality por observación. Nunca copiar flujos V4.4 no demostrados.

## B3 — Decisiones técnicas, alternativas, STOP

A. Elegida **condicionalmente**: un `PreparedPlan` canónico con exactamente dos nodos (Household + Finance), una única `RealityTransactionScope`, dos bindings con autoridad propia, un final gate comprobando ambos grants en COMMIT y un receipt genuino; *solo si* las invariantes y el esquema SQL seleccionado lo permiten.
B. Si Finance9 y Household16 no comparten backend transaccional compatible/validable en la misma generación, **STOP** y documentar diseño de integración/migración aislada con replay/backup, permisos y aceptación aparte; no fingir atomicidad.
C. DESCARTADAS: dos llamadas Apply consecutivas; una saga/compensación posterior presentada como commit atómico; aceptar solo autorización de uno; reutilizar un lector READ_ONLY como grant; debilitar kernel, cambiar catalog 180 sin delta; habilitar pagador o APIs externas.
D. Paquetes coherentes con B1–B5 diferencial por paquete, permisos individuales de <=20 rutas exactas; mínimo de commits administrativos, pero nunca saltar preflight/guard/CAS/B7.

## B4 — Contrato de extremo a extremo y paquetes de ejecución

**Contrato W06**: desde un usuario/sesión DEV local autenticada se crea intención comercial Household y asiento Finance en una sola Review canónica de dos nodos y un fingerprint, con precio/moneda/cuenta/fecha explícitos. La autorización por objeto y owner se verifica al admitir, al entrar en APPLYING, por nodo dentro de transacción y en final COMMIT. Rechazo de cualquiera => **ningún efecto Household, ningún movimiento Finance y ningún recibo COMMITTED**. Éxito => ambos efectos, **un solo receipt+transactionId** con referencias verificables. La reconciliación UNKNOWN solo consulta el mismo receipt existente; nunca emite segunda operación por reintento. Una operación simulada no habilita pagos/egress/stock.

**W06-0 — Compatibilidad y autoridad READ_ONLY, puerta GO/NO-GO**:
auditar `RealityStore` SQL16/Finance9 y las rutas reales de transacción; localizar grants auténticos de ambos owners, ticket/generación y foreground; comparar identidad SQLite, materialGate/locks, punto de COMMIT, revoke/ABA y `Workspace`. Entregable: matriz exacta por archivo/blob/contract, plan de prueba y decisión GO/NO-GO. Si no hay host conjunto viable, STOP con dependencia explícita, sin inventar DONE.
**W06-1 — Plan y Review compuesto DEV**:
un solo immutable `PreparedPlan` de dos nodos, orden/topología deterministas, datos de moneda/cuenta/precio, intent key/fingerprint único, a partir de tokens locales autorizados. Los dos permisos siguen separados. Nunca entregar `ApplyPlan` mutante a UI ni permitir revisión obsoleta.
**W06-2 — Binding doble + transacción física única**:
host aislado y acotado con un solo `Reality.run(transactionId)`; implementar en este scope ambos bindings reales, preflight de ambos, recheck y final commit gate para dos grants y un recibo único. Si el segundo binding falla o se revoca, rollback total incluyendo cualquier efecto del primero; no Outbox externo ni stock físico.
**W06-3 — Recovery, receipts y Undo/corrección**:
separar crash antes y después de SQL COMMIT, idempotencia de intent y receipt, UNKNOWN fail-closed, reconciliación sin segundo Apply, restauración con generación distinta y corrupción/adulteración. Undo/corrección con recibo compuesto y trazabilidad, sin asumir que las compensaciones individuales implican atomicidad del Undo conjunto.
**W06-4 — Aceptación integral DEV**:
dos operaciones auténticas en el mismo SQLite/Reality, una sola revisión y dos autoridades, fixture Finance y Household reales, recibos/ledger y originals inmutados; CI dirigida con XML originales, evidencia de falla entre nodos y rollback, recuperación, guardia/permiso y un checkpoint W06 B7. Android API35 sólo si cambian UI/capacidades de Android; Moto G15 físico NOT_RUN. Publicar GO W07 **solo si** W06 B7 demuestra la condición técnica completa; la política de pagos/productivo sigue OFF y W07 requiere permiso propio.

Rutas CANDIDATAS por evaluar, NO READY: `v5/kernel/apply/src/main/kotlin/ar/com/faro/v5/kernel/apply/ApplyTransactionExecutor.kt`, `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt`, `v5/app/src/main/kotlin/ar/com/faro/v5/app/S4W01B2D1ActiveFinanceApplyHost.kt`, `v5/app/src/main/kotlin/ar/com/faro/v5/app/S4W05ManualPurchaseDevApplyHost.kt`, `v5/app/src/main/kotlin/ar/com/faro/v5/app/S4W00D2CompositeApprovedReviewScope.kt`, `v5/owner/finance/src/main/kotlin/ar/com/faro/v5/owner/finance/api/FinanceEntryRecordBinding.kt`, `v5/owner/household/src/main/kotlin/ar/com/faro/v5/owner/household/api/HouseholdManualPurchaseReview.kt`, test/workflow W06 nuevos. Cambiar una ruta requiere nueva auditoría exacta. NO cambiar código señalado solo porque figura como candidato.

## B5 — Matriz adversarial W06-T01..T20

| Test | Condición / evidencia obligatoria |
|---|---|
| T01 | Dos efectos reales en un solo `Reality.run`, mismo transactionId y receipt |
| T02 | Segundo binding falla después del primer cambio: 0 cambios en ambos ledgers, 0 receipt |
| T03 | Falla del primer binding: 0 cambios, 0 receipt |
| T04 | Revocación de grant Household antes de COMMIT: rollback completo |
| T05 | Revocación de grant Finance antes de COMMIT: rollback completo |
| T06 | Ambos grants presentes al aprobar pero uno se revoca al entrar APPLYING: STOP |
| T07 | Principal/ACL cruzado entre owners: denegar, 0 leaks/efectos |
| T08 | Generación/puntero/epoch ABA cambia: plan stale STOP |
| T09 | Fingerprint/precio/moneda/cuenta cambia tras Review: invalidar aprobación |
| T10 | Reintento/doble tap de intención idéntica: 1 COMMITTED/receipt |
| T11 | Doble entrada Chat/SmartCompra con same intent: deduplicación real |
| T12 | Crash JVM antes del segundo binding/COMMIT: 0 efectos durables |
| T13 | Crash tras COMMIT antes reflejo Workspace: mismo receipt reconciliado, no replay |
| T14 | UNKNOWN con receipt ausente: fail-closed, no nueva compra ni gasto |
| T15 | Source/receipt adulterado, journal/fence o hash no coincidente: rechazo |
| T16 | Copia/restauración multi-owner y WAL: sin cambiar originales ni perder transacciones |
| T17 | Undo/compensación integral trazada y autorizada, sin efectos unilaterales |
| T18 | Monedas diferentes/incompatibles, cuenta ausente o importe inválido: STOP |
| T19 | Compra + asiento Finance no implica recepción ni mutación de stock |
| T20 | No Outbox/Internet/pagos externos; API35 sólo si interfaz alcanzada |

La matriz T01–T20 es **diseño, NO_RUN**. Los casos negativos deben inspeccionar SQLite/receipts antes y después; no conformarse con una excepción o pantalla verde. Reutilizar XML B7 previos como baseline sin contarlos como nuevas ejecuciones.

## B6 — Ejecución futura (sin habilitación)

**NO_RUN, NO_READY, NO código W06 modificado.** Dot debe obtener guardia documental de este precook, revalidar B1–B5 contra HEAD real y terminar primero W05 hardening, emitir un READY **individual y exacto** para W06-0 si implica código. Tomar CAS y liberarlo por ciclo; B7 posterior verifica XML originales por SHA; no emitir W07 READY por inferencia.

## B7 — Criterio y handoff

**NOT_RUN.** W06 solo termina cuando se verifica una transacción real de dos owners con 1 commit/receipt, rollback de todos los efectos bajo fallas/revocación, crash/retry/UNKNOWN, y pruebas originales CI por SHA. `W07 = BLOCKED` mientras W06 no esté certificado. V2 y SQL16 productivos, pagos, stock de usuario, operaciones bancarias, egress externo, Auto/Noche y APIs pagas OFF. `main`/V4.4 sin cambios. El próximo agente no debe reducir estos límites ni tratar esta preauditoría como permiso.
