# W09-E3B · Lectura conjunta de necesidad y evidencia comercial sobre SQL16 DEV
Unidad S4_W09_E3B_SQL16_SELECTED_COMMERCIAL_READ_DEV. E3A debe estar B7 antes de READY. Scope de backend interno, no montaje Android ni W09 GLOBAL.

## B1 — Delta comprobado
W04 E2A prueba el contrato local sólo Household10/Evidence2; W05 usa SQL16. La ruta W04 exige su propio perfil Household10 y otro launcher estricto. `RealityStore.household10ActiveDevReadForTrustedHost` no puede usarse en SQL16 activo. Evidence2 `SealedCommercialEvidence2SnapshotReader.read` usa immutable y rechaza sidecars, inadecuado para el activo. SQL16 `useSql16DevPinnedReadStores` abre los cinco stores, incluyendo Evidence con READONLY|NOFOLLOW, ya bajo lease/gate y pin de activo. Reutilizar ese mismo recurso/identidad, no abrir un grafo extra.

## B2 — Reutilizar
`readValidatedHousehold10Rows` debe pasar definiciones Salud SQL16 y la necesidad OPEN exacta bajo perfiles activos DEV autorizados, sin exponer todo Reality. Reusar el decoder SQL de Evidence2 (MISSING termos sigue distinto de UNKNOWN) y el cómputo de watermark de `EvidencePortabilityProjection.commercialStagedTyped` sobre conjunto completo antes de filtrar por SKU. Reusar los scopes `Household10DevReadScopeOwner` y `CommercialEvidence2DevReadScopeOwner` para dos decisiones independientes y verificar ambas antes de emitir/observar, entregar únicamente DTO seleccionable. Nada de precio vigente, stock o pagos.

## B3 — Alternativas y límite
SQLite WAL https://sqlite.org/wal.html y transacciones https://sqlite.org/lang_transaction.html: la conexión read-only del store activo conserva WAL, no immutable=1 ni checkpoint; usar transacción deferred sólo de lectura y release, no prometer snapshot atómico entre archivos para procesos que ignoren el lease. Android sandbox oficial https://source.android.com/docs/security/app-sandbox: descartar transferir datos W04 a W05, o modificar app-id para heredar una autoridad. La quiescencia cooperativa + identidad del grafo se mantiene durante la observación. Toda denegación anterior se mantiene; los tests usan fixture DEV verificado, no autenticación de usuario ni aprobación para montar fachada.

## B4 — Rutas exactas
- v5/evidence/src/main/kotlin/ar/com/faro/v5/evidence/SealedCommercialEvidence2SnapshotReader.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevPinnedHouseholdSession.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- .github/workflows/faro-v5-w09-e3b-active16-selected-commerce.yml

Separar API de read sobre conexión ya abierta de la lectura sellada existente, preservar íntegra la protección de staged. Custodia existente: comparar primero puntero real completo, mantener validación física y cinco cierres. Tickets internos de dos owners separados, no estimulación por Intent/strings/modelo, mismo principal técnico/generación/pin, vencimientos y epoch observados, referencia exacta revocable. Ninguna promoción de scopes de otro dominio (Finance, Kitchen, W06). Emitir/admitir scopes internos sólo después de dos decisiones independientes e identidad actual; cada uno ligado a su objeto específico y al contenido real; doble verificación de watermark y revisión. Salida sólo necesidad exacta y registros tipados del producto exacto, sin handles. Dos casos JVM: lectura real seleccionada en SQL16 privado con dos needs y dos SKU tipados; negar individualmente ambas autorizaciones, otra referencia/objeto, revocación y nueva secuencia; comparar full pointer y originales íntegros, no cambios a receipts/stock. En esta unidad no se certifica un fixture WAL-only para Evidence2 si no se incluyó, Android sigue aparte; el reader debe operar en conexión read-only WAL-aware.

## B5 — Decisión de producción
GO para componente de backend privado tras guardia y READY exact6 si E3A previo es B7; no dar por probado un actor Android real, integración Home/Chat, fuente de precio actual ni W09 global. Si falta versión exacta, contrato de evidencia o cualquiera de los dueños/seal, falla sin devolver una parte. Mantener versionado, JSON original y CI, no revalidar suites W04/W05 completas fuera del delta. H4, main, V4.4 y efectos productivos intactos.
