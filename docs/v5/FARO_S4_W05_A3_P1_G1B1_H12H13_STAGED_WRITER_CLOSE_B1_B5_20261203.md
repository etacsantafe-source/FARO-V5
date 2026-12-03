# FARO V5 · G1B1 · escrituras de target STAGED 12/13 y cierre del owner
## B1 — Delta
La base restore V8/F9–H11 de la composición cerrada H12/H13 ya tiene camino verificado en la preauditoría precedente. En la continuación estrictamente STAGED, las rutinas directas de migración Reality12/13 y de purchases/compensations READWRITE abren SQLite bare, aun con pin/fence del stage. Un cierre nativo incierto debe salir tipado para que el ya certificado verifiedArchiveClose del replay y leaseFence.checked de la composición no traten un target incierto como resultado normal. Los puertos/readbacks readonly y cinco stores de capture no se repiten. H14–H16 productores separados tienen aquí sólo harness de test; mantener sus permisos y no tocar sus ports READWRITE en este delta.
## B2 — Reusar
Reutilizar trackBundledResources en Reality, el owner/lease vivo, y el tránsito tipado existente H12/H13. Dejar mismos open flags, PRAGMA, SQL, datos, commits/replay e identidad stage. No introducir otra conexión o permisión de entrada y no mezclar con V4.4.
## B3 — Semántica
Agregar tracking solo a los cuatro opens READWRITE sobre target STAGED. Tipar y retener cierre nativo, conservar excepciones primarias, no tratarlo como autorización para otro replay. La protección del origin activo (sin cambios de pointer, ninguna nueva escritura al origin) sigue en las mismas fences como antes. Guardar las mismas pruebas de rollback ordinario. Simular en hooks de fase existentes una señal tipada en salida después de cambiar esquema en el target y antes del write de rows; verificar no avanza el puntero, fase posterior no se ejecuta y no se confunde con Blocked recuperable. No afirmar fallo nativo por esa simulación.
## B4 — Exact7
Unidad `S4_W05_A3_P1_G1B1_H12_H13_STAGED_WRITER_CLOSE_DEV`:
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold12PurchaseRowsPort.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold13CompensationRowsPort.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold12StagedFilePort.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold13StagedFilePort.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household12V9StagedReplayTest.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household13V10StagedReplayTest.kt`
- `.github/workflows/faro-v5-p1-g1b1-h12h13-staged-writer-close.yml`
23 resultados JVM: 9+1 H12 replay, 9+1 H13 replay y 3 de composición real ClosedH12. Revalidar selección por clase y hooks contra el HEAD. Originales XML y guard, sin duplicar unidades certificadas.
## B5 — GO condicional
Sólo después de B7 de la base restore, guard y READY exact7. El cierre de G1B requiere matriz completa todavía; no iniciar G2–G5 hasta aceptación. No activar SQL16 ACTIVE, V2 productiva, Apply, pagos, stock real o Auto/Noche. Main/V4.4 intactas.
