# W07-D2 · Compra financiada y cronograma mensual · B1–B5 diferencial
Base 3262a04ec6a34866f4cc1c438772faad533bc634. W07-A, B+C y D1 se reutilizan. Este contrato no autoriza pagos, transferencias, stock físico, montaje Android ni cambios productivos.

## B1
P07 D08/D09/D12 y P08 §9; W06 B7 global, W07-A B7, B+C B7 y D1 B7 en el puntero. El catálogo BINDABLE N-027 ya contiene finance.schedule.create; Reality16 hereda finance_schedule y las tablas ACL y apply_attempt. El writer puro de compromisos usa la conexión suministrada; la entrada genérica finance9CommitmentWriteForDevOnly sigue limitada a Reality9, y no se monta en Reality16. El grant cash de W06 y W07 no autoriza schedule y no debe hacerlo. La identidad de compra es compartida para evitar duplicados cash/financiado en el mismo root; fingerprint, nodos, política y grant son distintos.

## B2
Reutilizar W06 core/pinned owner, workspace CAS y BEGIN/COMMIT/rollback, y W01 writer de Schedule exclusivamente desde el binding nuevo. Del antecedente V4.4 se conserva la separación obligación/egreso, no sus permisos. La única Review en DEV presenta obligación mensual, cuenta, moneda, número, monto, total y primer período; no afirma pago ni genera gasto. La cotización viene de Household y el Schedule de un hecho Finance independiente identificado por compra/cuenta/principal/generación, no de chat ni de la aceptación humana.

## B3
SQLite upstream (https://sqlite.org/lang_transaction.html, https://sqlite.org/wal.html, https://sqlite.org/copyright.html, dominio público): un escritor por vez y rollback dentro de una conexión; WAL no garantiza atomicidad de transacciones distribuidas. Se excluyen dos Apply, ATTACH y compensar tras dos COMMIT. Reutilizar la única transacción existente y verificar filas y un recibo físico tras reabrir. SQLite no autentica dos autoridades ni zonas temporales; añadir pruebas de vigencia y modalidad, grant exacto, rollback tardío y recuperación sin replay. No usar la API de Finance9 genérica ni aflojar su versión.

## B4
Modo opt-in W07 financiación, excluyente con modo contado y W06; no leer plan financiado en recuperaciones de contado o Undo histórico. Reserva y consume grant de finance.schedule.create, cuenta y generación exactas, mediante el owner admin específico separado de Review, y compara ambos hechos actuales antes de COMMIT. Una compra Household y un finance_schedule MONTHLY de D1 en una única transacción, sin finance_entry ni stock; cuenta/currency y fuente Finance selladas en la dependencia canónica. Paso posterior a COMMIT sólo observa PREPARED/COMMITTED, exige recibo, compra, los campos originales del cronograma y el grant gastado ligado; no reejecuta. Una compra no puede ser admitida con dos modalidades, incluso con otra conversación.
Rutas literales:
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16AtomicAdmission.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16FinanceGrant.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16FinancePolicyOwner.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16PinnedCore.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevW07FinancedTerms.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevW06CanonicalReview.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevW06PinnedHost.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- .github/workflows/faro-v5-w07-financed-purchase.yml

## B5
GO acotado a financiación mensual uniforme, misma moneda, sin cuota cobrada o cancelación; CI JDK21 con XML original para: compra+cronograma exactos y único receipt, grant de contado no habilita plan y no permite cambiar modo, pérdida Finance al final aborta ambos y no deja recibo, observación de COMMITTED perdida recupera sin segundo efecto, y regresión de compra cash. Ante cualquier falla no se certifica. Acreditación/reversa D3 y global E quedan pendientes. Sigue sin Android, productivo, pago ni movimiento real.
