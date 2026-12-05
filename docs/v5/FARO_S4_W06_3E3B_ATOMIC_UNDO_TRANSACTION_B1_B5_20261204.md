# W06-3E3B · Núcleo transaccional de Undo sobre etapa aislada DEV
Base de código: a018c933e6d7409f6118885d0bbe3f6d6f21efa3; B7 3E3A en este mismo checkpoint. No habilita el host ni T17.

## B1
Prueba 3E0: FK recíprocas impiden ambas reversas parciales y conservan el original, pero antes sólo había recibos provisionales de test, sin ciclo PREPARED/COMMITTED. 3E1 autentica origin Review, recibo, seal v2 y dos efectos; 3E2 prepara dos nodos y un fingerprint, sin escritura Reality. 3E3A liga un préstamo sincrónico y cinco identidades con FileLock a un stage inactivo distinto. RealityStore/Finance W06 version 16 no aceptan el ledger de versión 17; no modificar modos productivos ni adoptar un contexto de Apply existente para este Undo.

## B2
Preservar V4.4 únicamente como antecedente de recibo e idempotencia, sin tocarlo. Reutilizar puertos y decisión de ApplyTransactionExecutor, decode canónico de W06 y constraints de 3E0. Adaptar la barrera inmediatamente antes de COMMIT de 3B. Dos roles y nodos no equivalen a dos transacciones. No convertir un gasto revertido en INCOME, ni cambiar recepción, stock, pagos u outbox.

## B3
Rechazar habilitar v17 en RealityStore general, reutilizar ENTRY_RECORD, duplicar su ACL o hacer dos commits. Seleccionar adaptador narrow DEV aislado, actual SQLite con FK y WAL/FULL, sin publicar la conexión. API interna: dos autorizaciones independientes invocadas para facts tipados por el harness; no emite grants ni acepta booleanos provenientes de UI. El digest de la custodia se recibe del staging previo, no del mismo fichero. Las conclusiones de atomicidad material se acotan al fixture DEV; autenticación operativa de los propietarios y la publicación segura de la etapa siguen como requisitos para un host real.

## B4
Rutas exactas:
- v5/kernel/contracts/src/main/kotlin/ar/com/faro/v5/maintenance/FileDevRootLease.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06DevUndoTransaction.kt
- v5/store/reality/src/test/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16AtomicCoreTest.kt
- .github/workflows/faro-v5-w06-dev-undo-transaction.yml

Extender el testigo para devolver la ruta Reality verificada, no conexión ni permiso. Abrir sólo esa ruta en el perfil v17; verificar esquema/SQLite y cierre. Identidad Attempt estable por receipt de origen (sin repetir si cambia fingerprint); PREPARED durable sólo tras plan coincidente y ambas autoridades, fallo posterior reconciliable sin replay. Transacción business única: revalidar origen y facts dentro del bloqueo, insertar fila Household del plan y luego fila Finance con keys y monto exacto; un recibo y paso a COMMITTED todavía provisionales para el bundle. Exigir autorización independiente Household/Finance, frescura, custody y dos efectos inmediatamente antes de commit. ROLLBACK total al fallar un nodo/revocar o incumplir reglas, y ningún retry que suponga que UNKNOWN es ausencia. Reconciliación y finalización real Workspace/owners quedan separadas; no exponer una segunda vía al runtime normal.

## B5
GO acotado para comprobar cuatro casos de SQLite sobre copia genuina de origen W06: ambas filas y único receipt linked y COMMITTED; falla de Finance después de Household revierte todo excepto PREPARED; revocación/expiración al final impide COMMIT aun con receipt provisional; ejecución repetida o PREPARED pendiente no duplica reversas. En cada caso comparar origen bytes y verificar que stock, pagos y outbox quedan intactos. Sin host, portabilidad v17, Android, activación ni B7 T17. W07 BLOCKED.
