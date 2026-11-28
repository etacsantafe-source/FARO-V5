# A3A1C2 · Filas Cocina sobre SQL16 STAGED

Unidad `S4_W05_A3A1C2_SQL16_KITCHEN_STAGED_ROWS_DEV`. Baseline funcional `14f2275d2a121f7230025f597affc629e74addc1`, A3A1C1 B7 PASS, CI 46199714938 y guardia 46199714909 SUCCESS.

## B1 — Evidencia

SQL16 agrega seis tablas STRICT y append-only. V13 ya contiene los seis tipos canónicos, pero pertenecen a generación, que depende de Reality. SQL16 puede leer stock, Needs y Finance9 mediante puertos sellados explícitos. Los eventos de Cocina referencian transacciones Reality y los vínculos a stock dependen de eventos existentes SQL15.

## B2 — Reutilización

Mover los tipos de fila V13 a Reality manteniendo forma, nombres y enums; el codec cambia sus imports y conserva su formato. Incorporar puerto SQL16 STAGED con el patrón de apertura no-follow, SQLite WAL FULL, lease y readback de los puertos existentes. Recuperación idempotente con igualdad integral de las seis secciones.

## B3 — Decisión

Sólo los targets sellados SQL16 con DDL canónico se admiten. Insertar filas de Cocina en una transacción después de validar esquema e integridad. Ordenar por dependencias de revisiones y FKs para restaurar. Verificar transacciones referenciadas contra recibos y estado COMMITTED de Reality. Stock y recibos originales son el contexto del restore y no se vuelven a aplicar. Verificar que la proyección histórica quede igual antes y después de insertar. Rechazar stage parcial o distinto, rollback ante cualquier error y comprobar readback antes y después de commit. La llamada de generación que autentica V13, verifica Review/Apply y compone este puerto se implementa en la siguiente unidad.

## B4 — Rutas exactas

- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold16KitchenRows.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold16KitchenRowsPort.kt`
- `v5/store/reality/src/test/kotlin/ar/com/faro/v5/store/reality/RealityHousehold16KitchenSchemaTest.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household16Fbs2Codec.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16Fbs2CodecTest.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household15V12StagedReplayTest.kt`
- `.github/workflows/faro-v5-s4-w05-a3a1c2-sql16-kitchen-rows.yml`

## B5 — Pruebas y límites

Roundtrip de seis tablas, idempotencia y preservación de historia SQL15, falta de recibo COMMITTED, conflictos parciales y de origen, rollback al revocar lease, lectura sellada y versión exacta. JVM por SHA con XML original del puerto y regresión FBS2v13/puente. Los fixtures SQL prueban el puerto, el cutover aún requiere origen real del flujo Review/Apply. ACTIVE, writers de Cocina, Aplicar stock, V2 productiva, pagos, Android y Auto/Noche quedan fuera del alcance.
