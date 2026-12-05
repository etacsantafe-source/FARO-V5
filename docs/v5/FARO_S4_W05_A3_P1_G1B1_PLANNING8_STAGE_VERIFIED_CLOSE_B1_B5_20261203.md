# FARO V5 · G1B1 · Planning8 STAGED: cierre antes de publicar VALIDATED

## B1 — Delta de fuente
El cutover de target ya preparado no cubre el productor de un nuevo STAGED. En `FaroV5WorkspaceV2StageOwner.stageFreshPlanning8AndVerify` cada owner se crea/cierra por separado; luego se abren dos grafos temporales (primer V2 y V2 Planning8), ambos usan close legado que puede consumir errores. `FaroV5Planning8DevStageJournalOwner.verifyExactlyEight` vuelve a abrir antes de STAGED/VALIDATED con el mismo problema. Callers: el host Planning8 de Core comparte lease; `ClosedHousehold12DevMaintenance` usa este mismo materializador bajo `withClosedLease`, que no propaga el tipo en el catch. `stageFreshAndVerify` genérico también prepara otros flows y queda con su comportamiento anterior. No se trata de restore sobre el source origin.

## B2 — Reusar
Reutilizar `StoreCloseUnverified`, `closeVerifiedDev`, el flag de cleanup parcial, y `FaroV5DevCutoverLeaseFence.checked`. No introducir otro writer ni propietario de SQLite. Mantener verificador deny-all del staged básico, schemas existentes, comparación de full pointer y los B7 del cutover/selector. No hay equivalente verificable en V4.4.

## B3 — Semántica
Hacer opt-in sólo para materialización Planning8 decidida: tipar/retener cierre individual que falla, preservar causa primaria y suppressed, verificar close de los dos grafos y del temporal de StageJournal antes de devolver. El host Core revalida el mismo root lease y deja PREPARING sin adoption si la verificación nueva no terminó. Si el STAGED durable está en recovery, no promover VALIDATED mientras exista incertidumbre. La rama ClosedHousehold12 que reutiliza el productor usa `checked` de su fence durante el callback y conserva cuarentena del mismo canal. No se certifican los otros lectores raw de su archive/replay; son otra frontera de datos y deberán revalidarse por separado.

## B4 — Exact8 y evidencia
Unidad `S4_W05_A3_P1_G1B1_PLANNING8_STAGE_VERIFIED_CLOSE_DEV`:
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5WorkspaceV2StageOwner.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Planning8DevStageJournalOwner.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt`
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2Planning8DevHost.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household13Evidence2DevJournaledCutover.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5WorkspaceV2Planning8StageOwnerT2Test.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Planning8DevStageJournalOwnerT2Test.kt`
- `.github/workflows/faro-v5-p1-g1b1-planning8-stage-close.yml`
JVM dirigido Java21: 12 XML: 5+5 regresiones de las dos suites existentes y dos casos nuevos. El workflow de host Core existente puede aportar su regresión de 8 si el caller cambió y están los originales; no dispararlo de nuevo. (1) una excepción de close cruda tipada retiene owner y conserva primary; retorno normal requiere cierre; (2) falla simulada de cierre después del chequeo real de cinco DBs deja PREPARING, pin original y ninguna admisión ni reanudación implícita. Verificar XML originales, nombres/cantidades contra cada fuente y distinguir simulación de falla nativa. No repetir B7 previos.

## B5 — GO condicional
Sólo después de B7 Planning8 cutover, guard documental SUCCESS, READY independiente y preflight exacto de ocho rutas. Si el stage deja de ser nuevo/no activo, el lease deja de observarse o la cuarentena es incierta, STOP sin rollback fuera de las facultades existentes. G1B no cierra sólo por este delta; queda composición de archivo/copia y cierre integral. SQL16 ACTIVE, V2 productiva, Apply, pagos, stock real y Auto/Noche OFF. main/V4.4 intactas.
