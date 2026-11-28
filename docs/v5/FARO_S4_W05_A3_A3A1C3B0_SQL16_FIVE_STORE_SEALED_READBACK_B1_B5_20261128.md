# FARO V5 · W05-A3A1C3B0 — readback sellado de cinco stores sobre SQL16 STAGED

Unidad candidata: `S4_W05_A3A1C3B0_SQL16_FIVE_STORE_SEALED_READBACK_DEV`. Base: `59d66315b137a967f670b83c2f1a01d6f4814cae` (A3A1C3A B7 PASS, guardia `46202476619` SUCCESS, XML 24/24). **Estado B1–B5 DOCUMENTADOS COMO DELTA; NO READY; B6/B7 NO RUN**. Prohibido declarar A3A1C3B completo.

## B1 — Evidencia concreta y brecha
- A3A1C2 expone `RealityHousehold15ConsumptionRowsPort.captureTrustedSealedStageSixteen`, `RealityHousehold11NeedsRowsPort.readTrustedSealedStageSixteen`, `RealityFinance9SealedReadPort.readTrustedSealedStage16` y puerto tipado Cocina. A3A1C3A aporta reinicio poblado por igualdad de Cocina. Estos puertos, por separado, **NO equivalen** a una lectura integral de cinco stores.
- `FaroV5Household13V10StagedReplay.observeForVerification` y `capture` aceptan `stageFourteen` o `stageFifteen`, pero carecen de `stageSixteen`; seleccionan `FaroV5GenerationStoreGraph.openValidatedHousehold15ArchiveStage` y lectores exact15.
- `FaroV5GenerationStoreGraph.openFinance9ArchiveStage`, `requireSealedHouseholdArchiveStage`, `openValidatedV2Internal` y `requireStrictV2StoreSchemas` carecen de una ruta de archivo SQL16 sólo lectura. `RealityStore` tiene `householdStage15ReadOnly`, pero no admite 16. Sin esas cercas, abrir una SQL16 con un perfil SQL15 falla o permitiría una degradación ficticia; no modificar el user_version para eludirlo.
- `FaroV5Household15PreCutoverReadback.verifyOnly` es exact SQL15 y **no acredita** cinco stores en SQL16. El lector SQL16 debe continuar propagando `PreparedPlanEnvelopeVerificationPort` hasta Workspace, sin aceptar planes preparados sin verifier.

## B2 — Reutilización frente a V4.4 y V5
Reutilizar sólo el patrón V5 de apertura sellada y graph readonly que hoy valida cinco stores en Stage15. Mantener las cinco autoridades, checks exactos de esquema y WAL, no-follow/nlink, sidecars ausentes, origin CAS/ABA y Root lease. No importar V4.4 ni activar el host de aplicación. Preservar cualquier tabla Cocina y stock existente de forma estrictamente observacional.

## B3 — Decisión propuesta
Introducir un perfil `householdStage16ReadOnly` **separado y mutuamente excluyente** de Stage15 y de cualquier writer/ACTIVE. Exigir versión 16 exacta y DDL Cocina exacto antes de abrir grafo; usar la lectura tipada SQL16 de stock, Needs, Finance9 y Cocina, y capturar Workspace, Auxiliary, Web/CommercialEvidence desde el mismo stage sin mutaciones. Añadir opción `stageSixteen` al readback semántico que reconstruya el mismo FBS2v13 **base cinco-store** a partir del stage 16, verificando estado del principal, secuencia y referencialidad.
El método de lectura debe comparar snapshot esperado contra el observado **completo**, no sólo conteos, esquema y receipts; comprobar fingerprints de cinco archivos antes/después. No publicar un token de writer, una revalidación de plan ni un Apply a partir de una lectura. El V13 original cifrado y su pin siguen perteneciendo al orquestador C3B1, no a esta capa.

## B4 — Rutas candidatas y puertas
1. `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt`
2. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt`
3. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household13V10StagedReplay.kt`
4. `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16SealedFiveStoreReadbackTest.kt` (nuevo)
5. `.github/workflows/faro-v5-s4-w05-a3a1c3b0-sql16-five-store-readback.yml` (nuevo)

**Aún no son rutas exactas autorizadas.** Revisar los imports y otros helpers reales del grafo/RealityStore antes de otorgar READY. Si falta modificar módulos adicionales, publicar delta y guardia antes de B6. La unidad anterior C3A está cerrada y no se repite.

## B5 — Pruebas y rechazos obligatorios
- B0-T01..T03: identidad de cinco stores y stock/Needs/Finance9 contra misma copia SQL15, con Cocina poblada y sellada; bytes inmutables.
- B0-T04..T06: rechazo de Stage15 por lector16, Stage16 por lector15, esquema/trigger alterado y WAL/sidecar/NOFOLLOW inválidos.
- B0-T07..T09: origen ABA, planVerifier faltante para planes en Workspace, principal equivocado y lectura tras revocar lease.
- B0-T10..T12: mutación de Workspace, Evidence2 o Auxiliary que no altere el ledger de stock; detectar diferencia de cinco stores, no certificar un readback parcial; cero flags writable/ACTIVE.
- Exigir CI dirigida por SHA exacto, XML originales con conteo real, guardia SUCCESS, B7 separado y writer liberado. No inventar un conteo 12/12 antes de ejecutar.
- Un fixture COMMITTED de SQLite NO demuestra un Apply genuino. Origen Review/Apply real, replay V13 integral, journal y cutover siguen en unidades C3B1/C4 con permisos nuevos.

## Estado y secuencia
A3A1C3A B7 PASS -> este B0 READ_ONLY del grafo -> B1 replay V13 autenticado y SQL16, con recuperación idempotente y pin original -> C4 readback/precutover journal y cutover SQL16 -> A3A2 recetas CRUD. Todos exigen READY propio. V2 productiva, stock real, pagos, Auto/Noche, Internet pago, G15 físico y main/V4.4 OFF/no tocados.
