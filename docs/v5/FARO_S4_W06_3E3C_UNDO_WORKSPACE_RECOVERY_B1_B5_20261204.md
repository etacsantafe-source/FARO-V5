# W06-3E3C · CAS Workspace y recuperación sin replay de Undo DEV
Base funcional 7e81f92487674f778b0cb8e94cadc829d3849fd9, B7 de la transacción aislada 3E3B en este checkpoint; no READY en este documento.

## B1
El núcleo de Undo liga dos nodos a un único PREPARED y COMMITTED en SQLite. El resultado repetido es UNKNOWN seguro, no entrega un recibo verificado. Workspace necesita verificar el intento real, marcar APPLYING por CAS y observar sólo un COMMITTED exacto. Los receipts originales conservan sello v2; la reversa está ligada por w06_undo_bundle a las dos filas append-only. El lector de origen hoy rechaza un Undo anterior, incluso cuando una reconciliación sabe qué recibo exacto busca.

## B2
Reutilizar contratos BeginApply, MarkRecovering y ObserveCommitted existentes, y el patrón receipt-first de V4.4 sin cambios a V4.4. Reusar la transición anterior W06-3A pero no su decoder de compra/gasto ni su policy. No reusar aprobación vieja como autoridad para un Undo. Revalidar la misma Review nueva, envelope exacto y conversación, en el mismo préstamo físico. Intentos y receipts para el CAS siempre salen del SQLite raíz y jamás de una vista del solicitante.

## B3
Rechazar devolver “éxito” si existe cualquier fila COMMITTED, crear un intento al reanudar, reintentar UNKNOWN o escribir el journal Workspace bajo una transacción Reality abierta. Elegir PREPARED durable primero, transición Workspace sin transacción Reality activa, luego un único COMMIT material. Reconciliar por lookup sólo lectura del bundle exacto y sello v2, comprobando ambas filas, términos y claves; ninguna autorización transaccional se invoca para observar una ejecución histórica.

## B4
Rutas exactas:
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06DevUndoTransaction.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06DevUndoOriginReader.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06DevUndoReviewedHost.kt
- v5/store/reality/src/test/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16AtomicCoreTest.kt
- .github/workflows/faro-v5-w06-dev-undo-workspace-recovery.yml

Perfil interno DEV, host no registrado: puerto TrustedConversationApplyReviewPort se inyecta desde workspace elegido y custodiado por fixture. Vuelve a leer exactos APPROVED, envelope, v17 y permiso de ambas autoridades configuradas antes de PREPARED, obliga BeginApply y vuelve a comprobar el sucesor antes de COMMIT; desvincula leases del lookup histórico. Buscar historial sólo desde APPLYING/RECOVERING_UNKNOWN exactos, con identidad y receipt deterministas de la clave, plan interpretado de nuevo, vínculo al receipt fuente y sus facts y ambas reversas exactas. El lector de origen permite observar una fila ya revertida sólo en el caso de recibo esperado explícito no usado en admisión nueva. Usar callbacks de fixture acotados para caracterizar los cortes; no afirmar halt JVM si sólo se simula la pérdida de observación. No ampliar rol o export.

## B5
GO acotado: 4 casos dirigidos sobre dos SQLite reales (Workspace y Reality): Review aprobada→APPLYING→COMMITTED y receipt correlacionado; COMMIT real con observación perdida→reconcile sin autoridad ni duplicado; PREPARED sin receipt→UNKNOWN sin replay; envelope/contexto alterado o receipt ajeno→rechazo, cero nueva escritura. Mantener prueba genuina de cambio de revisión y autorización independiente. Los casos de corte local no sustituyen prueba física W06 global/T17. W07 BLOCKED.
