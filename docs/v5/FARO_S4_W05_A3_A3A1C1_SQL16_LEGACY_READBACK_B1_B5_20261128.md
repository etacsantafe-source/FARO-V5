# A3A1C1 · Lectura sellada del historial existente sobre SQL16

Unidad `S4_W05_A3A1C1_SQL16_SEALED_LEGACY_READBACK_DEV`. Baseline funcional `dfe4fe590ee29a8cd22aeb2183ddf66e90c87c32`, A3A1C0 B7 PASS, CI 46199028874 y guardia 46199028779 SUCCESS.

## B1 — Evidencia

SQL16 STAGED ya pasó el B7 del esquema. La migración es aditiva. Las APIs SQL15 esperan exactamente 15 y la proyección de consumo depende de reservas, compensaciones, compras y recepciones. Needs y Finance9 usan validación de schema separada y deben conservar sus formatos semánticos.

## B2 — Reutilización

Reutilizar lectores tipados, checks de DDL, validadores de referencias y de balances, y apertura sellada immutable/no-follow sin sidecars. Mantener las entradas antiguas exactas. Añadir entradas SQL16 explícitas para stock histórico, Needs y Finance9 con la cerca de exclusividad al entrar y al terminar y DDL Cocina validado en la misma conexión. Los formatos de datos de los owners no cambian.

## B3 — Decisión

Leer directamente SQL16 con proyecciones verificadas. Nunca cambiar PRAGMA user_version para reutilizar lectores ni aceptar una versión arbitraria bajo una API SQL15. No introducir writes, filas de Cocina, nuevas rutas de grafo ni cutover en esta unidad. A3A1C global conserva la exigencia de origen COMMITTED real y readback integral antes de mover ACTIVE.

## B4 — Rutas exactas

- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold15ConsumptionRowsPort.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold15ConsumptionSchema.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold14ReservationRowsPort.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold14ReservationSchema.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold13CompensationRowsPort.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold12PurchaseRowsPort.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold11NeedsRowsPort.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityFinance9SealedReadPort.kt`
- `v5/store/reality/src/test/kotlin/ar/com/faro/v5/store/reality/RealityHousehold16KitchenSchemaTest.kt`
- `.github/workflows/faro-v5-s4-w05-a3a1c1-sql16-sealed-legacy-readback.yml`

## B5 — Pruebas y límites

- Migrar una réplica de SQL15 con stock y Finance9 no vacíos. Comparar proyecciones tipadas 15 y 16 y bytes de ambos archivos antes y después de las lecturas.
- Las entradas SQL15 deben rechazar un SQL16 y viceversa. Rechazar DDL Cocina manipulado, lease revocado y sidecars. Verificar que no aparezcan sidecars ni cambie user_version.
- CI JVM por SHA, XML de esquema SQL16 y regresiones de esquema/reader SQL15. B7 sólo certifica lectura sellada de proyecciones antiguas. Faltan las filas Cocina, el readback integrado y el cutover. V2 productiva, stock real, pagos y Auto/Noche OFF.
