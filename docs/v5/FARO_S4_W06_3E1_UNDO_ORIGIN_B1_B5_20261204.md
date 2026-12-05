# W06-3E1 · Origen exacto de la reversión conjunta, sin nueva autoridad
Base a8c6554b7be427974896364dd1ec667b29621b01. Ledger W06-3E0 3/3 y T16 W06-3D verificados.

## B1
La capa física pos-SQL16 sólo garantiza el par de filas y los receipts; no prueba que esa compra y ese EXPENSE representen el intento original ni que sigan siendo reversibles. W06-3A liga dos nodos exactos, tx, receipt y sello v2 y no toma clock/grant vivos. Origen para Undo requiere Review COMMITTED y sobre canónico, no pendiente ni un valor de UI. Primera unidad sólo lectura sobre stage DEV post-SQL16; no autoriza Undo de historia sólo APPLYING ni apertura/activación del formato nuevo.

## B2
Reusar semántica V4.4 de verificar recibo/autoridad antes de reversar y criterio fail-closed del Undo Cocina/Planning, sin adoptar payload de un owner ni trasladar authorityToken. Del core W06 reusar shape y sello v2; extraer overload puro usando generación y principal exactos en lugar de requerir una autoridad de Apply. No repetir B7 existentes.

## B3
USAR una única consulta SQLite de las dos filas, journal y receipt bajo la misma custodia: https://www.sqlite.org/wal.html. Un snapshot consistente no equivale a autorización. DESCARTAR usar sólo label v2, comparación de saldo, búsqueda de receipt por ID sin fingerprint, o sellar a partir de datos presentados por un cliente. Mantener dos pasos: probar origen y volver a autorizar/revalidar antes de COMMIT nuevo; no intentar ROLLBACK del anterior. N-016 undo.execute puede aislarse con payload específico en una unidad posterior; no registrar descriptor ni reutilizar grant Finance ENTRY_RECORD en ésta.

## B4
Rutas exactas:
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06DevUndoOriginReader.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16AtomicAdmission.kt
- v5/store/reality/src/test/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16AtomicCoreTest.kt
- .github/workflows/faro-v5-w06-dev-undo-origin.yml
Lector interno y sólo lectura: versión/DDL exactos del stage, source (generationId,sequence) y principal canónicos, Review COMMITTED correcta, decode canónico del plan y mismo tx/receipt/fingerprint, filas de compra y EXPENSE exactos, v2 recalculado con moneda y tiempos persistidos. Excluir compra recepcionada, gasto ligado a transferencia/pago y reversa existente. Volver a validar la custodia antes de devolver datos; ninguna Review se crea ni reserva, ninguna autorización se imputa al testigo. No exponer token de Workspace. Reutilizar fixture con COMMIT W06 real v2 en copia privada y mantener originales.

## B5
GO acotado, tres pruebas dirigidas con SQLite real: origen positivo v2 exacto sin mutación; rechazo de Review no confirmada, fingerprint/receipt o par generación/sequence equivocados y sello alterado; rechazo con recepción previa o Undo ya consumido, sin afectar originales. Esta unidad no monta host activo, no resuelve reautorización ni certifica T17. W07 sigue BLOCKED.
