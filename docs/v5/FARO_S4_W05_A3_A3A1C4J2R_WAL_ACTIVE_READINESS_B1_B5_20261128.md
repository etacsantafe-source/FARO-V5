# FARO V5 — W05-A3A1C4J2R · SQL16 pre-switch WAL-aware read readiness (B1–B5)

Fecha local 2026-11-28, repositorio etacsantafe-source/FARO-V5 rama work/s3-night-20261102.
BASE REVISADA `9203cb9c0c1650111af059859716549edf0c3037`. **SOLO PREAUDITORÍA DOCUMENTAL; B6 NOT_RUN, B7 NOT_RUN, NO READY.** Unidad candidata `S4_W05_A3A1C4J2R_SQL16_WAL_AWARE_READINESS_DEV`. No modificar puntero, no ticket/journal adicional, no SQL16 ACTIVE ni cutover. No heredar permiso C4J1, que quedó BLOCKED.

## B1 — Evidencia verificada, dependencia y brecha
- C4J1 ticket SQL16 y journal RESTORE `PREPARING→STAGED→VALIDATED` **B7 PASS scoped DEV 8/8** por CI `46213754188`, artifact XML `15290454429`, código `2b4fef300e3d1c292d50316c9bfc2c6d5584cc57` y guard código `46213754329` SUCCESS. Cierre en HEAD `9203cb9c0c1650111af059859716549edf0c3037` con guard final `46214118321` SUCCESS, writer RELEASED época2344 y permiso consumido BLOCKED. J1 no ofrece start/switch/recover activador.
- C4J0 testigo SQL15 COMPLETED ante sucesor exacto B7 PASS 14/14 (CI 46211900894); C4P genealogía Review/Apply COMMITTED real→SQL15→original V13→SQL16 STAGED B7 PASS 2/2 (CI46210262254); C3B2 SQL16 SEALED original V13 readback 9/9. No repetir.
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt` blob `95b92e4695ea3cb3a8a607241fbb1c9c5f3e1466`: `openValidatedHousehold16ArchiveStage` es sólo STAGED; `requireStrictV2StoreSchemas` veta `householdStage16 && activeGeneration`; `inspectActiveHousehold15DevReadOnly` sí posee patrón de root lease+full pointer+grant y WAL-aware.
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt` blob `601239cfc80e73de1f7220cd3a734bbd47d602c2`: SQL16 se admite como `householdStage16ReadOnly` con `?mode=ro&immutable=1`, MaterialWriteGate null; no hay bandera/acceso tipado SQL16 ACTIVE (contrasta con SQL15 `householdActive15DevReadOnly` con WAL y gate).
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold16KitchenRowsPort.kt` blob `cdccbc9ecc3261590f5309dd901156ba8e12be13`: `captureTrustedSealedStageSixteen` también abre `immutable=1`; la validación de seis secciones Kitchen y referencias COMMITTED existe pero `capture(db)` es privado. No usar lectura `immutable=1` en una selección ACTIVE que puede tener WAL comprometido.
- `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/ValidatedGenerationActivation.kt` blob `b5d7e2f25875e4416ca09f26ed39dce4c999f01f`: `GenerationPreSwitchAdmissionPort` requiere un host que pueda abrir realmente la generación destino antes del pointer CAS; un stub `true` sería falso certificado. **Bloqueo arquitectónico:** J1 VALIDATED no habilita por sí solo SQL16 ACTIVE.

## B2 — Reutilización y comparación de alternativas
- V4.4 sólo UX, no trasladar sus DB ni su mecanismo de guardado. Mantener 5 stores, Evidence≠Reality, writer CAS único, owner DEV LOCAL_ONLY y Review/Apply productivos OFF.
- Reutilizar `FaroV5GenerationStoreGraph.inspectActiveHousehold15DevReadOnly` como referencia de lease y WAL-aware, `FileActiveGenerationPointer` full sequence, `ActiveSqlitePreflight`, `RealityHousehold15ConsumptionRowsPort.captureConnectionOnSixteen`, `RealityHousehold16KitchenSchema.requireDefinitions` y el mismo chequeo de COMMITTED que `RealityHousehold16KitchenRowsPort` usa para Cocina.
- No copiar `FaroV5Household16PreCutoverReadback` para certificar ACTIVE: depende de stage SEALED, pin original y `immutable=1`, intencionalmente incompatible con ACTIVE.
- Después de R: C4J2S selección durable/rollback/recovery con `GenerationSwitchCoordinator` y pre-switch runtime auténtico. Después de S: host ACL read-only SQL16 seleccionado en unidad propia si el contrato lo requiere; no conceder stock writer por accidente.

## B3 — Investigación técnica, evaluación y decisión
Fuente primaria SQLite WAL `https://www.sqlite.org/wal.html`: los lectores deben incluir frames WAL comprometidos y el conjunto de varios DB no es una sola transacción atómica multiarchivo; no usar `immutable=1` para lectura ACTIVE. SQLite `https://www.sqlite.org/uri.html` sobre URI `immutable`: no asumir ausencia de cambios en una DB activa.
A) Pasar el pin Stage16 al puntero activo sin abrir host: **DESCARTAR**, el runtime aún lo rechaza y no maneja WAL.
B) Relajar el chequeo `householdStage16 && activeGeneration` para reusar el lector STAGED: **DESCARTAR**, se saltearía la admisión y el snapshot active.
C) Preparar una **readiness inspección de candidato SQL16** bajo el puntero SQL15 aún seleccionado, root lease y gate de mantenimiento, abrir una sesión `SQLITE_OPEN_READONLY` WAL-aware sin immutable, validar SQL16/schema/5 stores/Kitchen/full pointer y cerrar; devolver resultado tipado sin seleccionar. **ADAPTAR**, luego enlazar una admisión ACTIVE dev distinta y testearla en C4J2S/R final.
D) Activar stock o Cocina como efecto colateral: **DESCARTAR**; no grant productivo ni pagos.

## B4 — Contrato separado y rutas candidatas (NO READY)
Unidad sugerida R: `S4_W05_A3A1C4J2R_SQL16_WAL_AWARE_READINESS_DEV`.
1. `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold16KitchenRowsPort.kt`: lector tipado de seis secciones sobre conexión READONLY WAL-aware prestada por root/owner, que reutiliza `capture(db)` y verifica receipts, no publica Kitchen ni usa `immutable=1`.
2. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt`: método propio de `inspectSql16CandidateReadinessDevReadOnly`, con root lease y materialWriteGate, origen SQL15 full pointer exacto, target SQL16 SEALED, chequeo cinco stores con `ActiveSqlitePreflight`/SQLite URI read-only *sin* immutable, Finance9/Workspace/Evidence/Auxiliary intactos; sin abrir un graph ACTIVE shipping ni reemplazar `requireStrictV2StoreSchemas` por bandera permisiva.
3. `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16WalReadinessTest.kt` (nuevo): usar fixture J1 certificado SOLO en ámbito test, no ticket SQL16 ficticio; assert SQL15 pointer no cambia, lectura WAL-aware, hash/igualdad semántica de las cinco DB y Kitchen, admisión false ante sidecars sucios o snapshot inconsistente, root ocupado, revocación y ABA. No declarar que SQL16 está ACTIVE ni certificar un host posterior al switch.
4. `.github/workflows/faro-v5-s4-w05-a3a1c4j2r-wal-readiness.yml` (nuevo), Gradle directed, XML JUnit original, guard y preflight exact4.
Posible dependencia adicional `RealityStore.kt` sólo si las APIs anteriores no pueden mantener una sesión OPEN_READONLY segura y validación de todos los stores; **si necesaria, actualizar B1–B5, ampliar rutas exactas y nueva guardia ANTES de READY**. No introducir esta ruta furtivamente.
R no puede emitir `start`, `switch`, `recover`, `Rollback`, `ACTIVE`, abrir app productiva ni registrar Apply.

## B5 — Matriz de pruebas/STOP y condiciones de apertura futura
- R01: comprobar SQL15 COMPLETED por C4J0 y SQL16 ticket VALIDATED por J1; stage SQL16 original V13 verificado, sin pointer switch.
- R02: leer contenido WAL-aware, foreign keys, `PRAGMA quick_check` y esquema SQL16 exacto; verificar six Kitchen y que snapshot no cambia bytes ni crea sidecars de escritura.
- R03: abrir bajo root lease/owner y material gate cerrado; denegar root ocupado, grant revocado, puntero ABA antes/durante/después, stage/realpath con link o hardlink, WAL corrupto o frame no admitido.
- R04: transacciones SQL de aplicación no son permitidas; no `UPDATE`/Apply, no stock writer, no segundo durable ticket/journal.
- R05: exigir que `GenerationPreSwitchAdmissionPort` en C4J2S use esta lectura real, sin `true` sustituto ni `immutable=1` activo. C4J2S probará crash en SWITCH_PREPARED/SWITCHED/recover/rollback y posterior reader seleccionado bajo nuevo permiso.
- R06: CI JVM XML original + guard por SHA, Android API35/APK/G15 NOT_RUN hasta unidad posterior. No inventar PASS.

Puerta siguiente: revisar HEAD después de esta publicación, guard documental SUCCESS, congelar rutas exactas y dependencias efectivas, emitir NUEVO permiso READY individual sólo para R, previo a cualquier B6. C4J2S y productiva V2/pagos/stock real/Auto/Noche OFF sin excepción. Main/V4.4/S2/A1/A2 intactos.
