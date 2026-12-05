# W07-D1 · Financiación, beneficio posterior y reversión · B1–B5 diferencial
Base f7565e72bd85d87ffb989424df302d1f1ac133e3; Review/contado B+C certificado en este checkpoint. Este paquete no concede Apply.

## B1
P07 D08/D09/D12, C02/C03/C07 y PX14/PX16/PX18; P08 §9. A y B+C distinguen cotización/egreso local/beneficio condicionado. En HEAD, RealityStore.finance9CommitmentWriteForDevOnly y PaymentForDevOnly requieren ACTIVE9; el host pinned SQL16 sólo da policy/grant para ENTRY_RECORD autoritativo W06. FinanceCommitmentCreate.Schedule y FinanceCommitmentPayment ya tienen tipos/constraints; no confundir que existan tablas con un permiso de mutación en SQL16.

## B2
Reusar contrato Finance Schedule y recibo exacto, precedentes V4.4 sobre compensación trazable y separación cash/deuda, sin reutilizar autoridad histórica. W06 y B+C permanecen byte-intactos. No tocar checkout ni efectuar pagos externos.

## B3
Evitar sustituir cuota futura por Expense, usar el grant de contado para declarar compromisos, o inferir un cobro por un monto estimado. Primero una frontera financiera pura para condiciones y claves: cronograma mensual uniforme exacto, beneficio no devengado/candidato de acreditación vinculada, una reversa de pago sin crédito posterior sólo con evidencia explícita y enlazada. Los resultados son entradas para futura Review, no ledger. Parciales, cuotas no uniformes sin términos exactos, reversa con reintegro acreditado, puntos, cambio de divisa y multicuenta se deniegan. Persistencia requiere su propio paquete e identidad Finance; no se autoaprueba por este B5.

## B4
Rutas exactas:
- v5/owner/finance/src/main/kotlin/ar/com/faro/v5/owner/finance/api/W07DeferredFinance.kt
- v5/owner/finance/src/test/kotlin/ar/com/faro/v5/owner/finance/api/W07DeferredFinanceTest.kt
- .github/workflows/faro-v5-w07-deferred-terms.yml
Validar origen de compra y cuenta/moneda, evento distinto de reserva, rango de tiempo, recibo original y revisión de hechos. Generar ID determinista por compra/recibo y operación (sin depender de hora cambiante o canal). Candidato Schedule usa una sola obligación prevista, nunca Expense; beneficio esperado separado, acredita sólo si el hecho positivo y la condición coinciden en plazo, recibo, monto y scope; otra observación del mismo beneficio no crea otra identidad. Reversa exige hecho explícito de Finance de ausencia de crédito asociado y constancia inequívoca posterior que no coincide con el receipt antiguo. No APIs ni productivo/Android.

## B5
GO acotado a seis JUnit originales: tres cuotas 120000 exactas, rechazar división/fechas/rango inválidos, reintegro esperado no es candidate acreditado, acreditación ligada con dedupe entre observaciones, discrepancias y tiempos se rechazan, reversa con prueba sin crédito y STOP si ya existe o falta certeza (no editar ledger). B7 sólo este contrato; D2/D3 necesitan probar conexión de grants y commit/recuperación. W07-E pendiente.
