# W06-0B · Caracterización física SQL16 (TEST_ONLY, B1–B5)

## B1
HEAD d050840c1b33d7eddb94930cc1874d40ae63953b, guardia 47308495064 SUCCESS, writer RELEASED 3005, permiso BLOCKED. Reutiliza el precook W06 y el diagnóstico W06-0 del mismo HEAD. La nueva prueba monta un archivo desechable migrado con los instaladores reales de Reality 8→16 y sus constraints, sin root ni datos de usuario. Referencias: RealityHousehold16KitchenSchemaTest, RealityHousehold16StagedFilePort, RealityHousehold12PurchaseSchema y RealityStore.validateExistingFinanceLayout.

## B2
Reutilizar setup de esquema y WAL de W05; no se repiten pruebas certificadas, no se copia código de V4.4. W01 Finance9 y W05 SQL12/16 mantienen autoridades separadas. No se cambia núcleo ni se publica un nuevo opener.

## B3
GO sólo para caracterizar la capacidad física con un archivo temporal. Probar (1) dos filas sintéticas de los ledgers reales, más recibo de prueba, bajo un solo BEGIN/COMMIT y reabrir; (2) fallar por FK del gasto después de insertar compra, revertir, reabrir y contar cero; (3) verificar que los perfiles SQL16 activos y Finance ACTIVE9 siguen siendo incompatibles, sin otorgar un grant. El resultado no certifica Apply, B7 global, cuentas de usuario ni la matriz T01–T20. La migración y las comprobaciones SQLite son reales, los datos son sintéticos.

## B4
Unidad S4_W06_0B_SQL16_PHYSICAL_SCOPE_TEST_ONLY. Exact2:
- v5/store/reality/src/test/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16PhysicalScopeTest.kt
- .github/workflows/faro-v5-w06-sql16-physical-scope.yml

Workflow dirigido JVM Linux/JDK21, sólo esa clase. Preflight del padre READY; preservar XML original y verificar exactamente 3 casos, sin fallos ni skips. No tocar workflows anteriores ni Android. W06-0C puente funcional requiere su propio delta y READY.

## B5
Riesgos: no usar ATTACH ni abrir db de usuario; fixture confinado en TempDir, foreign_keys ON, WAL, SQL estático y conexiones cerradas. Verificar ausencia de compra, asiento y recibo tras fallo usando nueva conexión, y sin recepción, stock ni Outbox en ambos escenarios. No dejar escritos en perfiles activos existentes, no simular autorizaciones y no elevar un NO-GO global. Tras guardia de este documento, se permite READY estrictamente TEST_ONLY de las dos rutas anteriores. W07/pagos BLOCKED, todas las funciones productivas OFF.
