# FARO V5 — A3A1C3B0 · revalidación para B6 (DEV aislado, SQL16)

Estado: **READY acotado para B6, B7 pendiente**. Fecha: 2026-11-28.
Unidad: `S4_W05_A3A1C3B0_SQL16_FIVE_STORE_SEALED_READBACK_DEV`.
Base verificada: `19ee5355f008b8b31aaa71666e8e4bb1ac85a847`, descendiente de `59d66315b137a967f670b83c2f1a01d6f4814cae` y código C3A `d781147558b025fcd4bfe55fb1f723c26d5ed05f`.
B1–B5 ya documentados en `docs/v5/FARO_S4_W05_A3_A3A1C3B0_SQL16_FIVE_STORE_SEALED_READBACK_B1_B5_20261128.md` (blob `68cbc5d33322488eb683139640998447b172c5d9`); no se rehacen. Guardia documental `46202587502` **SUCCESS** sobre `8658a7792177902ae6a86e2aec5a326d024af0e2`. El puntero `19ee5355f008` es solo un checkpoint posterior.

## Revisión de rutas reales, antes de dar permiso

- `RealityStore.kt`: el perfil `householdStage15ReadOnly` está cerrado a schema 15, `PRAGMA foreign_keys`, read-only `immutable=1`, flags de no-mutation y `isPlanningBackupSchemaMounted`; agregar un perfil 16 **distinto** sin volverlo writable ni aceptar 15.
- `FaroV5GenerationStoreGraph.kt`: `openValidatedHousehold15ArchiveStage` enlaza `openFinance9ArchiveStage`, `requireSealedHouseholdArchiveStage`, `requireStrictV2StoreSchemas` y `openValidatedV2Internal`. El perfil 16 debe propagarse a **todas** estas cercas y retener `planVerifier` real cuando Workspace contenga planes; exigir exactamente cinco stores sellados, sin sidecars, symlink ni nlink>1, target STAGED inactivo y pointer origin estable.
- `FaroV5Household13V10StagedReplay.kt`: `observeForVerification/capture` solo admiten 14/15; extender modo `stageSixteen` mutuamente excluyente conservando sección histórica base 13, stock/Needs/Finance9 y captura multi-store; la sección Cocina tipada SQL16 se verifica por su lector propio, **no** se degrada al formato V13 ni se reescribe.
- Los otros dos archivos autorizados son una prueba JUnit focalizada nueva y workflow dirigido nuevo. No hay permiso para tocar migrador, Apply, journal, ACTIVE, schemas SQL15 ni otras rutas. Si apareciera import/helper adicional necesario, **STOP y delta B1–B5 + nuevo permiso**, nunca expandir scope silenciosamente.

## Aceptación mínima y adversariales

1. Igualdad completa de readback de cinco stores entre original sellado y SQL16 STAGED: Workspace, Auxiliary, Reality (stock, Needs, Finance9, Cocina), Web y CommercialEvidence/Evidence2. Controlar bytes/fingerprints antes y después; no basta comparar tablas contadas.
2. Rechazar lectura cruzada 15/16, DDL/trigger adulterado, sidecar/WAL, enlaces, principal equivocado, identidad de generación, ABA o lease revocado.
3. Rechazar planes de Workspace sin `PreparedPlanEnvelopeVerificationPort`; no reconstituir un plan COMMITTED si no puede verificarse.
4. Cambios en Workspace, Auxiliary o Evidence2 deben romper igualdad del conjunto aunque stock quede idéntico.
5. Sólo B6 exact5 tras preflight sobre HEAD de permiso, CI dirigida por SHA y XML originales; B7 independiente. Fixture SQLite no demuestra Apply real.

**Fuera del alcance:** replay autenticado V13→16, pin original, cutover, stock.consume real, preparación multiingrediente, Android/API35/APK, G15 físico. V2 productiva, pagos, Auto/Noche OFF. Se preservan main, V4.4, S2 y A1/A2/C3A certificados.

**Siguiente:** B6 sólo con permiso `READY` de esta unidad, writer CAS independiente, HEAD/guard y preflight exactos. Nada aquí constituye B6/B7 PASS.
