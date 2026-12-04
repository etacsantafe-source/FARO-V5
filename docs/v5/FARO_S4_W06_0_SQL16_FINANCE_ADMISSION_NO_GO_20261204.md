# FARO V5 · W06-0: compatibilidad real y diseño del puente DEV

Resultado **NO-GO para conectar los hosts existentes**. Auditoría diferencial READ_ONLY sobre HEAD `7d1044849735187a3b1825cde314729345784834`; guardia exacta `47271159746` SUCCESS. W05 permanece CLOSED + HARDENED. No hay B6/B7 funcional W06, READY, CI funcional ni casos W06-T01–T20 ejecutados. Este documento no concede autoridad.

## B1 · Qué se verificó en el código vigente

| Frontera | Evidencia del HEAD | Resultado |
|---|---|---|
| Núcleo | `ApplyTransactionExecutor.kt:123-215`, blob `854f9f4ac4dae53e3892db8b3312e6befc65884d`; `RealityStore.kt:2237-2312,4949-4957`, blob `6297f6976edfc377978ebb7bd5a3d48bd2946f60` | Un mismo `RealityStore.run` sí admite varios nodos, un BEGIN IMMEDIATE y un COMMIT o ROLLBACK. No se puede pasar el scope a otra instancia de Reality: se exige el propietario del scope. |
| Formato físico | `RealityStore.kt:897-911,2962-2987,3542-3589` | La SQLite 16 activa DEV valida tablas Finance, incluido ledger, ACL y grants. El problema no es ausencia de tablas: tenerlas no habilita los writers ni demuestra persistencia multi-owner. |
| Household | `S4W05ManualPurchaseDevApplyHost.kt`, blob `76d9ee0fdecb4a3f254b1669895d033ee62198c8`, y `RealityStore.kt:978-1004` | Compra N-036 usa exclusivamente el host SQL12 y su propio fence. Su Review, binding y final gate son de un nodo. |
| Finance | `S4W01B2D1ActiveFinanceApplyHost.kt`, blob `99f63b63d0f6dce64b2bef2bd9579dce41d4a677`; `RealityStore.kt:213-224,1489-1543,2160-2235` | Finance W01 trabaja en SQL9 e identifica un único nodo. El emisor y consumo ACTIVE9 exigen esquema exacto 9. El perfil SQL16 excluye `financeActive9`. El binding de asiento no reemplaza el grant. |
| SQL16 DEV | `Sql16DevRecipeSaveHost.kt`, blob `30ad2c6a69e58672fd3ca29a74b76540dd561e8f`; `RealityStore.kt:369-394,2270-2295` | La admisión W05 exige plan de un nodo de Cocina y su efecto registrado. No autoriza `shopping.purchase.record` ni un nodo Finance. No reutilizar ni relajar este perfil. |
| Review y reintentos | `HouseholdManualPurchaseReview.kt`, blob `594088bb1ec8c709bd2e7f06d05b2b54fa5e59a9`; `FinanceEntryRecordBinding.kt`, blob `0ab0769372591f1484c742f1fd3f45c50d1d3a8d`; `ReviewedConversationApplyCoordinator.kt` | Compra no contiene cuenta, moneda ni importe; el binding Finance usa la cuenta viva. El coordinador tiene reconciliación por recibo existente, no reejecuta un APPLYING sin recibo. Todavía no hay deduplicación de intención W06 común a dos entradas. |

## B2–B3 · Decisión

Conservar los contratos P07 opción A y P08, los B7 de W01/W05 y el ejecutor existente. No usar un segundo host, dos transacciones, una saga, una conexión que se salte el ACL, ni un grant Finance9 reetiquetado como SQL16. Tampoco `ATTACH` entre archivos WAL para afirmar atomicidad ante caída. No se propone tocar los esquemas ni las autoridades productivas.

Objetivo del puente: una **nueva modalidad acotada de admisión W06 DEV** sobre la generación SQL16 de la copia aislada, con el mismo owner de root y un solo archivo Reality. Reutilizar tablas ya verificadas y los escritores y comprobaciones de negocio en adaptadores internos, sin abrirlos de modo genérico; si la forma de las tablas o la integridad del snapshot no es equivalente, tratar la migración como dependencia propia y no abrir el host.

## B4 · Paquetes y frontera del diseño

1. **W06-0B: puente de admisión y prueba física de caracterización.** Apertura dedicada con root lease vigente, full pointer exacto, identidad del archivo/sidecars y copia SQL16 aislada. Verificar tablas + constraints + FK/integridad usando el handle real, no solo `user_version`. Probar que un scope de otro host o un scope expirado se rechaza aun si repite transactionId; exigir identidad exacta del scope vigente en cada callback W06, no solo comparación de ID. Mantener excluyentes los perfiles W01 y W05. No trasladar grants viejos ni crear un grant por el solo hecho de abrir. Caracterización mínima: ambas tablas y grant/receipt en un solo handle; los métodos privilegiados deniegan sin ambos grants; rollback verificable después del primer efecto de prueba. Este paquete no aprueba la Review ni demuestra T01–T20.
2. **W06-1: intención canónica compuesta.** Congelar referencia de compra y cantidad/unidad, referencia de entrada y cuenta, código de moneda, importe menor entero positivo y clase EXPENSE, fechas, principal, generación completa, epochs y revisiones. Validar igualdad de precio/importe y moneda contra fuentes de ambos owners, sin confiar en campos de UI. Usar un identificador estable de intención compartido por ambos puntos de entrada, separado de conversación, nonce/attempt y selección foreground. Un digest distinto para la misma intención exige rechazo/nueva intención explícita; no hay reescritura del ledger. Dos nodos reconocidos, orden Household antes de Finance, sin Outbox. La Review no es un grant.
3. **W06-2: ejecución.** Bajo el mismo lease y gate en orden único, dos autorizaciones independientes y limitadas a objeto, identidad, policyEpoch, operación, fingerprint e intención. Comprobarlas en admisión, antes de cada binding y en el final gate. Un solo `Reality.run`; compra en `household_confirmed_purchase`, gasto en `finance_entry`, COMMITTED y receipt; ambos enlaces de autoridad y referencias deben quedar verificables contra ese recibo en la misma transacción; ninguna escritura externa. Si falla/revoca cualquiera, rollback total. Serializar revocación real hasta terminar COMMIT; no asumir que una lectura de epoch sola cubre esa ventana. Si el rollback o cierre no es verificable, poner host en cuarentena.
4. **W06-3/4: recuperación, Undo y aceptación.** Crash pre/post COMMIT en proceso separado, reconciliación por intento+receipt+ambas referencias exactas, UNKNOWN sin replay y sin informe de éxito. Undo autorizado por ambos owners con un plan separado y único COMMITTED propio enlazado al original; bloquearlo cuando exista recepción/consumos dependientes, no borrar originales ni confundir el asiento de reversión con un pago. Reutilizar T01–T20 y auditar archivos originales. Android sólo si se modifica esa superficie.

## B5 · Precondiciones del siguiente READY

Siguiente diferencial concreto: delimitar hasta 20 rutas para W06-0B (store Reality, apertura de mantenimiento, tests JVM y workflow), verificar layout real y contratos de ambos propietarios, definir cómo prueba revocación antes del COMMIT y exactitud de scope, y obtener guardia independiente. El GO de cualquier test-only no habilita bindings de producción ni es GO W06 global. No READY efectivo en este checkpoint.

## B6–B7 · Disposición

NO IMPLEMENTADO / NO RUN / SIN XML funcional W06. W06-1 a W06-4 dependen del puente. W07 BLOCKED, handoff solo READ_ONLY; V2 productiva, SQL16 productivo, pagos, banco, stock de usuario, Auto/Noche, APIs pagas y egress OFF. main y V4.4 sin cambios.
