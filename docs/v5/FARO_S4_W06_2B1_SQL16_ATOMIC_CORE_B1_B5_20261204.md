# W06-2B1: núcleo transaccional compra + gasto en SQL16 DEV
Base 1ecfbd5d56f1ccffeb9c9846c34e574f7322d14e; guardia 47320314376 SUCCESS, writer previo RELEASED 3023. W06-2A 1/1 XML original. No se reabre W05.

## B1
W06-0B demostró las dos tablas físicas en una SQLite; W06-0C comprobó reservar/consumir grant vivo, W06-1 la Review canónica, W06-2A la retención de historial sin retener autoridad. RealityStore.run y commit ya proporcionan una transacción y recibo. No hay conexión admitida que vincule las dos escrituras. La frontera SQL16 única debe quedar probada antes de montar persistencia de Review o habilitar el host.

## B2
Se reutiliza P07 opción A (una intención humana, dos autoridades, un COMMITTED), la semántica durable V4.4 sin copiar ni editar V4.4, el ApplyTransactionExecutor de V5, el escritor Household12 de filas (no su selector), y el grant SQL16 ya auditado. No se emplean dos Apply, compensación posterior, Finance9 ACTIVE, perfil de receta ni APIs externas.

## B3
Alternativas: dos conexiones/ATTACH o SQL lateral pierden la garantía del scope; una transacción de Reality con bindings cerrados la conserva. El permiso es para el núcleo interno, no para el montaje de un host ni una política que cree grants por demanda. Finance sólo admite una política preexistente exacta y vigente. El actor trusted DEV es un fixture de prueba; luego requiere root owner real y custodia de Household.

## B4
GO diferencial de núcleo interno con permiso exact5 separado tras guardia: v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt, v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16AtomicAdmission.kt, v5/store/reality/src/test/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16AtomicCoreTest.kt, v5/store/reality/build.gradle.kts, .github/workflows/faro-v5-w06-sql16-atomic-core.yml.
Perfil SQL16 DEV separado e incompatible con receta, READ_ONLY y otros writers. Un método interno acepta dos nodos exactos de compra/gasto, comprueba identidad de generación/principal, intento, cuenta, moneda y revisión de Finance; no hace montaje ni aprobación. Sólo sus bindings reciben el scope; confirmar referencia de scope y dos efectos, no Outbox, antes del único COMMIT. Consumir grant Finance y sellar procedencia en la fila nueva dentro de la misma transacción y sólo con el recibo provisional auténtico. Ante cualquier divergencia rollback total. Si ya existe intento durable no volver a escribir; la reconciliación del recibo queda para el host posterior. Si una reversión del motor no se confirma, cerrar admisión local; hook de cuarentena hacia propietario, vinculado en el host posterior. No añadir navegación, egress, pagos, ni disparar activación.

## B5
CI dirigida con SQLite DEV migrado de 8 a 16: dos escrituras + 1 recibo verificables tras reabrir; falta de política Finance después de la compra revierta ambos; expiración en el gate posterior a los efectos y al recibo provisional revierta ambos; deduplicación de intento y rechazo de perfil no admitido. Verificar FK, grant, revisions y cero mutaciones de stock/outbox. Las pruebas no certifican Workspace, revocación ajena a la root, reinicio global, T16 real ni Undo. No GO para W06 completo. W07 sigue BLOCKED.
