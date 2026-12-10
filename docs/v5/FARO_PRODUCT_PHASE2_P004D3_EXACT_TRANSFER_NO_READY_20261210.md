# Producto Primero · P0-04D3 · transferencia interna ficticia DEV

Unidad propuesta `S4_PRODUCT_FIRST_F2_P004D3_EXACT_TRANSFER_DEV`. Baseline `2ae1c4f3156ff43400cc8628e3318d60f8723b83`, [guardia 48548255201](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48548255201); writer observado RELEASED 3883. **NO READY**. Sin código, ejecución ni PASS para D3. Este alcance es transferencia sólo, no ingreso genérico ni cierre P0.

## B1 — Brecha y evidencia
P0F-W06 exige que el segundo efecto denegado revierta también el primero desde ProductFirst. W01 C0 ([CI 44325818697](https://github.com/etacsantafe-source/FARO-V5/actions/runs/44325818697)) certificó débito, crédito, vínculo y recibo sólo en ACTIVE9; `finance9TransferWriteForDevOnly` exige esquema 9. Su port no se puede montar en SQL16 ProductFirst. En el HEAD, `FinanceTransferRecordBinding` usa TRANSFER_RECORD; `recordFinanceTransfer` llama dos veces a `recordFinanceEntry` y escribe el enlace en el mismo scope. D2 certifica gasto/reinicio en un perfil de efecto único: no da permiso a ninguna pata de transferencia y anexar filas a su base invalidaría el testigo de su recibo.

## B2 — Comparación y reutilización
Conservar la confirmación y el recibo trazable de V4.4 descritos en P0 Finanzas sin portar datos, código ni guard de V4.4. Reutilizar el payload canónico, IDs deterministas de ambas patas, cálculo exacto de saldos y el binding W01. Adaptar de D2 el Workspace canónico seleccionado, lease, manifest independiente, fence de revisión y testigo ligado al COMMIT; no heredar ninguna raíz, operación, clave ni permiso. G5A no certifica este recorrido ni se repite completo.

## B3 — Decisión de arquitectura
[SQLite Atomic Commit](https://www.sqlite.org/atomiccommit.html) y [WAL](https://www.sqlite.org/wal.html): una sola transacción sobre la misma base Reality para débito, crédito, enlace, estado COMMITTED y receipt; no ATTACH ni dos Apply compensados. Workspace sólo confirma y después reconoce el recibo con su CAS. No reactivar ACTIVE9, habilitar la persistencia genérica ni permitir escribir patas por separado. No red, transferencias bancarias ni dinero real.

## B4 — Contrato y rutas exactas propuestas (14)
Una transferencia interna, sólo fixture, ARS 8,50, entre dos cuentas ficticias ARS distintas con aperturas confirmadas y saldo suficiente. No aceptar descubierto ni cambiar moneda. Raíz y generación SQL16 DEV aisladas, launcher ProductFirst DEV con enrolamiento de build autenticado, pin completo y credencial propia. Intento con selección y permiso revocable vinculados al Chat, dos gestos separados de Review y Apply; validar ambos IDs, importe, moneda, revisión, operación, scope e idempotency key. Mantener el port ACTIVE9 intacto. En el nuevo scope, sólo el método de transferencia privada puede escribir las dos patas exactas y ligadas; el port de entrada genérico no puede escribir ni una sola desde ese perfil. Exigir las dos filas y vínculo, revisión correspondiente y receipt antes del COMMIT bajo fence vigente, y corroborar con testigo durable para la recuperación. No afectar presupuesto, cuenta o gasto certificados ni propagarlos al gráfico de lectura.

1. `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt`
2. `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/Sql16DevFinanceTransferAdmission.kt`
3. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt`
4. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevProductFinanceTransferHost.kt`
5. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevSyntheticEnrollment.kt`
6. `v5/maintenance/build.gradle.kts`
7. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt`
8. `v5/workspace/src/main/kotlin/ar/com/faro/v5/workspace/ConversationWorkspaceStore.kt`
9. `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevAuthority.kt`
10. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFinanceSyntheticRead.kt`
11. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFinanceReadView.kt`
12. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductTransferReviewControls.kt`
13. `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4P004D3ExactTransferAndroidTest.kt`
14. `.github/workflows/faro-v5-product-first-p004d3-exact-transfer-android.yml`

## B5 — Prueba dirigida y STOP
- JVM/SQLite real: confirmar misma moneda y cuentas distintas con saldo suficiente y apertura confirmada; rechazar payload alterado, scope ajeno, segundo Apply, cuenta/moneda no esperada, chat/revisión obsoletos y archivo reemplazado. En fixture JVM separado y preautenticado, inyectar fallo en la pata de crédito después del débito; comprobar rollback de ambas patas, enlace, revisión y receipt sin relajar restricciones SQL. Probar revocación al COMMIT, ACK perdido y UNKNOWN sin reintento. Caso positivo: dos patas opuestas de ARS 850 minor, un vínculo, un COMMITTED/recibo, saldo combinado invariable, cero Outbox y cuatro companions intactos. Regresión diferencial de D2 en el código compartido.
- Android API35 sin red y fuente 200%, sin fixtures que inyecten aprobación: un Chat seleccionado, Review visible para las dos cuentas, confirmación explícita, un recibo, cambio de Chat y revocación, reinicio real de proceso en la misma instalación, reabrir y recuperar el mismo recibo sin repetir Apply. Identidad/root/hash y XML originales por SHA.
- STOP si hace falta una ruta fuera del alcance, permiso no válido, múltiples transacciones, apertura de un mutador genérico o aceptar evidencias ajenas. Compartir sólo el código de custodia previamente certificado, jamás un permiso. Sin trabajo G15, W11, producción, main, V4.4, Auto/Noche, recursos pagos ni datos reales. El ingreso genérico y G5 global quedan pendientes, no cubiertos por D3.
