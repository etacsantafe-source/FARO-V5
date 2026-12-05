# FARO V5 — W05 A3A1C3B1 · V13 original autenticado → SQL16 STAGED inactivo

Unidad: `S4_W05_A3A1C3B1_V13_SQL16_AUTHENTICATED_STAGED_REPLAY_DEV`. Revalidación independiente de B1–B5, fecha 2026-11-28.
Baseline: `dff356212d7535a309dc13ad888a3df5f32e3eb6`, rama `work/s3-night-20261102`, guardia del checkpoint B0 `46204958128` SUCCESS. **DOCUMENTAL SOLAMENTE, sin B6/B7 ni permiso READY en este commit.** B0 B7 PASS (CI `46204555878`, 23/23 XML, code `c87c0c94fa2a`, permiso B0 consumido). No repetir C0, C1, C2, C3A, C3B0 ni A1/A2.

## B1 — Evidencia exacta, brechas y dependencias

- Preauditoría heredada `docs/v5/FARO_S4_W05_A3_A3A1C3_V13_SQL16_KITCHEN_REPLAY_B1_B5_20261128.md` (blob `9343c83672de72df94c695a327087c60b2f71e8b`) registra 14 vectores para C3, sin autorización. El roadmap `docs/v5/FARO_S4_W05_A3_KITCHEN_INTEGRAL_ROADMAP_20261128.md` mantiene A3A1C DEV abierto.
- `FaroV5Household15V12StagedReplay.restoreAuthenticatedV13Base` (blob `b25af7bd7b6af1c4e91dac226b18d3f642b33db8`) reconstruye base SQL15 a partir del original V13 bajo un pin original y `MaterialWriteQuiescencePort`; **no** admite reanudar SQL16 y no debe ser invocado en esa ruta.
- `AuthenticatedHousehold13RestoreArchive.openV13Projection` abre FBS2v13 autenticado y devuelve el snapshot tipado y el wrapper del **mismo ciphertext**. `FaroV5Household16Fbs2Snapshot.matchesSource(origin)` liga generación y sequence; el cifrado original debe conservar identidad. El SQL15 replay ya posee `restoreVerified(...)` privado, que puede recibir ese wrapper con un puente mínimo internamente para evitar descifrar V13 dos veces.
- `RealityHousehold16StagedFilePort.migrateOrVerifyTrustedStagedSixteen` admite SQL15→16 o SQL16→16 con expectativa exacta (C3A 24/24 PASS); `RealityHousehold16KitchenRowsPort.restoreOrVerifyTrustedSealedStageSixteen` materializa seis secciones atómicamente y exige receipt COMMITTED (C2 54/54 PASS), pero son puertos sin autoridad de archivo/generación.
- `FaroV5Household13V10StagedReplay.observeForVerification(...,stageSixteen=true)` ya compara base histórica y cinco stores del SQL16 (B0 23/23 PASS), separado del lector Kitchen. `FaroV5Household12PurchaseSql12Port.requireSealedStage` exige 5 DB canónicas, WAL header, sin links/sidecars, `nlink=1`, puntero origin y target STAGED distinto.
- Falta un coordinador *no activo* que una criptografía, pin, replay SQL15, SQL16, Cocina y readback final bajo un **solo lease** sin emitir cutover ni promesa de Apply real.

## B2 — Reutilización V4.4/V5 y no regresión

V4.4 aporta únicamente UX conceptual; no copiar código ni backend. Reusar el mismo kernel/AtomicApply, Receipt y cinco owners V5, mismo control de generación, misma `FileRestoreArchiveIdentity`, quiescence y validación de `PreparedPlanEnvelopeVerificationPort`. No rebajar el schema 15 para leer 16, ni habilitar ACTIVE16, ni mezclar evidencia con Reality. Catálogo Kitchen existente no es autoridad de Apply. B0, C3A y C2 certificados siguen inmutables.

## B3 — Comparativa técnica y decisión

Opciones descartadas: (i) fingir SQL15 tras migrar SQL16 para ejecutar el replay anterior (rompe fence exacto), (ii) resellar V12 o crear pin nuevo (pierde identidad V13), (iii) actualizar sólo Kitchen sin verificar cinco stores (permitiría deriva), (iv) usar un fixture con `COMMITTED` insertado manualmente como ticket productivo. Se elige **una sola composición STAGED idempotente bajo lease**: descifrar V13 original una vez, reconstruir la base SQL15 sólo cuando `user_version <= 15`, migrar a SQL16, insertar/compare-only seis secciones Kitchen y verificar cinco stores+Kitchen contra el V13 original en una lectura sellada. En SQL16 ya poblado, sólo readback y pin exacto; **no escribir ni reejecutar SQL15**. Cualquier excepción rechaza con resultado de bloqueo, sin promover puntero.

Referencias independientes: SQLite WAL `https://www.sqlite.org/wal.html` (checkpoint y archivos sidecar; atomicidad sólo por base, no entre cinco DB), SQLite FK `https://www.sqlite.org/foreignkeys.html` (restricciones diferidas verificadas en COMMIT); prácticas de proyecto y licencias de Grocy `https://github.com/grocy/grocy`, KitchenOwl `https://github.com/TomBursch/kitchenowl` solo como referencia de UX, **sin integrar código/licencias**. Sin dependencias nuevas ni APIs pagas.

## B4 — Contrato B6 propuesto, EXACT4

Rutas funcionales cerradas, pendiente guardia documental y permiso independiente:
1. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household16V13StagedReplay.kt` — **nuevo** coordinador STAGED, lease/fences/identidad/hash original y readback.
2. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household15V12StagedReplay.kt` — **cambio mínimo** para que el coordinador pase el wrapper V13 autenticado + snapshot tipado al método interno de SQL15 ya validado bajo el **mismo lease**, sin reabrir/re-encriptar ni cambiar contrato V12.
3. `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16V13StagedReplayTest.kt` — **nuevo** test JVM del coordinador con sección vacía y poblada, interrupciones, igualdad e identidad.
4. `.github/workflows/faro-v5-s4-w05-a3a1c3b1-v13-sql16-staged-replay.yml` — **nuevo** CI de prueba dirigida exact4, preflight del permiso del parent SHA, Kotlin/Gradle y validación + preservación de XML originales, regresiones V12/13 y C3B0.

**Sin permiso** para modificar `RealityHousehold16StagedFilePort.kt`, `RealityHousehold16KitchenRowsPort.kt`, `FaroV5GenerationStoreGraph.kt`, Apply, runtime, producción o journal. Sus APIs actuales están preparadas. Si falta cualquier otra ruta: **STOP**, delta B1–B5 y nueva guardia/permiso. No mezclar docs/permiso y código funcional.

Algoritmo obligatorio:
- Previo: canonical inactive target, origin exacto, lease cerrado, sin WAL/SHM/journal ajeno en cinco stores, no symlink/hardlink, fuente != target, V13 canónico/tamaño/cifrado/principal/sequence válido. Encadenar bajo un único `withMaterialWritesQuiesced`; usar `heldLease` no-op *sólo dentro* del lease dueño, nunca como permiso.
- Descifrar **una vez** V13; guardar wrapper del ciphertext original; no resellar ni modificar archive; ligar snapshot a origin; verificar pin y seis secciones; calcular fingerprints si se abre una etapa SQL16 ya sellada.
- SQL9–15: delegar base replay SQL15 por proyección tipada original bajo lease común, migrar SQL15→16, recuperar/inserir/validar Cocina en una única transacción; `force` antes de lectura sellada. SQL16 ya existente: exigir pin original antes de leer, comparar seis secciones exactas y cinco stores, sin migración ni reescritura.
- Lectura final: `FaroV5Household13V10StagedReplay.observeForVerification(..., expected=snapshot.base.base.base, stageSixteen=true)` y `RealityHousehold16KitchenRowsPort.captureTrustedSealedStageSixteen == snapshot.kitchen`; en ambos casos fence de pin, lease, pointer original y hash/bytes de cinco archivos antes/después para reintento sin escrituras.
- Devolver únicamente `FiveStoreStagedRestoreResult.StagedVerified` o `Blocked` de una STAGED inactiva. No emitir selección, ticket, journal COMPLETE, ID de Apply ni ninguna autoridad ACTIVE.

## B5 — Matriz adversarial de la unidad

T01 archivo original V13 auténtico → SQL15 base → SQL16 vacío/poblado, 5 stores y Kitchen idénticos.
T02 reintento con mismo V13 y stage SQL16 íntegra, idempotente y bytes idénticos.
T03 error/interrupción entre base SQL15 y migración, reintento con pin original.
T04 error/interrupción después de SQL16 migrado y antes de insertar Cocina; no reejecutar SQL15.
T05 error/interrupción después de COMMIT Cocina; reintento por lectura de igualdad, sin reinsertar.
T06 V13 otra contraseña/alteración/años de versión/FBS2v12 → INVALID_ARCHIVE sin cambio.
T07 source != origin, sequence vencida y ABA pointer → ARCHIVE_IDENTITY_CONFLICT / deny.
T08 V13 original cambiando ciphertext aunque snapshot lógico igual → pin rechaza el reintento.
T09 SQL16 divergent/partial Kitchen, principal o receipt no COMMITTED → rechazo sin reparar.
T10 stock/Needs/Finance9 divergente con Cocina igual → rechazo por comparación cinco stores.
T11 Workspace/Auxiliary/Web/Evidence2 modificados con Reality intacta → readback no igual.
T12 WAL, SHM, alias, nlink >1, stage ACTIVE o revocación de lease → STOP, sin cutover.
T13 Workspace con planes sin PreparedPlanEnvelopeVerificationPort válido → fail closed.
T14 fuente SQL15 y puntero intactos; no journal, no writer real de Cocina, no ticket ACTIVE.

Ejecución de tests: número exacto se establecerá a partir del XML generado; no preasignar PASS. Correr regresiones `FaroV5Household15V12StagedReplayTest` (19 XML previos), `FaroV5Household16SealedFiveStoreReadbackTest` (4 XML previos), además de nueva clase. No inferir 14 casos nuevos implementados hasta certificar evidencia. Ante falla CI: B7 RED_FIX de la misma unidad y permiso existente, no saltar a C3B2.

**Puerta:** publicar este B1–B5 documental → guard SUCCESS → nuevo permiso READY EXACT4 en commit **sólo documental** → nueva guard SUCCESS → verificar preflight sobre parent SHA, adquirir writer CAS → B6 con código/test/workflow → CI exact SHA/XML original → B7 independiente; consumido/BLOCKED al PASS. Sin nuevos permisos para C3B2, C4 o A3A2. V2 productiva, stock real, pagos, Auto/Noche, main, V4.4, S2 OFF/intactos. G15 físico NOT_RUN.
