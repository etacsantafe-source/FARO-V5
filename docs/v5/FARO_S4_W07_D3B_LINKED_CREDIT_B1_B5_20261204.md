# W07-D3B · Acreditación local confirmada · B1–B5 diferencial
Base 1f994fa90f29d9f47561f30068fc5d88b10069ad. No inicia pagos externos ni registra créditos esperados. Reversa comercial durable y aceptación global no incluidas.

## B1
P07 D03/D08/D11/D12, C02, PX02/PX08–10/PX18: D3A confirma origen compra+egreso+receipt COMMITTED y sello de campaña/plazo; Finance aporta hecho positivo, D1 sólo genera candidato. Necesidad: ledger DEV y prueba durable, sin reinterpretar estimación.

## B2
Reusar V5 Workspace Review/CAS e infraestructura transaccional W06, origen D3A y clave D1; V4.4/P07 sólo referencia de separar asiento financiero por hecho y preservar historial, no heredar permisos V4.4 ni grant W06 de compra. Household certifica procedencia y Finance el acreditado; la materialización del ingreso tiene un único nodo mutante Finance, no cambia stock ni la operación comercial original.

## B3
SQLite upstream https://sqlite.org/lang_transaction.html y https://sqlite.org/wal.html (dominio público https://sqlite.org/copyright.html). Adaptar una conexión/COMMIT para entrada, grant y receipt; SQLite no autentica hechos comerciales. Rechazar segundo Apply, acreditar al simular, compensar cambiando el egreso original o autorizar con permiso de compra. Sin dependencia nueva.

## B4
Review nueva y determinista por compra/receipt, canal activo, esquema exacto de Finance ENTRY_RECORD INCOME. Plan liga origen, cuenta, moneda, importe, fecha, evidencia y revisión. ACL separada por dominio de principal únicamente para acreditar W07 y operación/objeto exactos, no grant original. La deduplicación dura por ID y grant; revalidación de custodia, autoridades, política, vencimiento y hechos inmediatamente antes del COMMIT. La prueba histórica comprueba receipt, efecto exacto, grant consumido y origen; no reejecuta. Origen vigente al iniciar, revalidado dentro de la transacción; sin otra ruta para reversa o pagos. D3C deberá demostrar exclusión mutua entre acreditación y reversa según contrato; no simularla aquí.
Rutas exactas:
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16FinanceGrant.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16PinnedCore.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16ReviewedApply.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW07AfterSaleCredit.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevW06PinnedHost.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevW06CanonicalReview.kt
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- .github/workflows/faro-v5-w07-linked-credit.yml

## B5
GO acotado a crédito DEV: gasto original intacto, ingreso 20.000 con un receipt nuevo; estimación y grant cash insuficientes; recálculo o repetición no duplica; pérdida tardía hace rollback total de la acreditación; reconciliar COMMITTED sin reejecutar. Prueba dirigida física SQLite y XML originales. Nada en producción, Android, Moto G15, main/V4.4, egress o dinero real. W07 sigue abierto.
