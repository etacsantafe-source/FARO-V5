# FARO V5 · G1B1 · archive restore del propietario H10
## B1 — Delta
El cutover H10 para ambos perfiles ya adquiría y verificaba un lease común en selección/health. Su runtime llama directamente a FaroV5Household10ArchiveCoordinator tras journal PREPARING; coordinator usa close legado en los grafos de restore y recaptura, y en el Aux4 inicial no Evidence2. Varios catches pueden traducir una incertidumbre a un Blocked recuperable antes de que el leaseFence.checked del runtime la vea. Es una composición diferente a la base H11 y a los writers STAGED12/13. La variante de prueba aislada sin lease mantiene sus defaults.
## B2
Reusar useVerifiedStagedOwner, cleanup parcial, StoreCloseUnverified, terminalUnverifiedDevClose y el existente FaroV5DevCutoverLeaseFence. La revisión de H11 ya tipó lectores y writers de SQL9/10 inferiores. No añadir owner, flags de autoridad, nombres de fichero, receipt, formato ni verificador nuevos. No repetir los B7 anteriores ni reusar evidencia mereciendo otro resultado.
## B3
El runtime bajo lease activa un opt-in sólo para el coordinator H10. Verificar cierre de ambos grafos y owner Aux4 transitorio, y preservar incertidumbre tipada/suprimida al atravesar los catches relevantes del coordinator y método interno de FiveStoreStagedRestore. Mantener errores ordinarios/rollback, pin, bytes y restore de ambas variantes. Si un cierre queda incierto, el root queda en cuarentena; no publica ticket ni avanza journal. No tocar producción, V4.4 ni SQL16.
## B4 — Exact6
Unidad `S4_W05_A3_P1_G1B1_H10_OWNED_ARCHIVE_VERIFIED_CLOSE_DEV`:
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household10ArchiveCoordinator.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household10DevCutoverRuntime.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5FiveStoreStagedRestore.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household10Evidence2CutoverRuntimeTest.kt`
- `.github/workflows/faro-v5-p1-g1b1-h10-owned-archive-close.yml`
18 casos dirigidos: 10 H10 perfil original, 7+1 Evidence2. Añadir una simulación usando el hook afterStore del coordinator dentro del owner real H10, vía seam interno; muestra pointer PREPARING sin avance, no ticket, no segundo lease. No afirmar falla nativa por esa simulación. Originales XML verificados y guard.
## B5 — GO condicional
Sólo tras cierre B7 STAGED12/13, guard documental y READY exact6. No elevar G1B ni iniciar G2–G5 sin matriz de aceptación. main/V4.4 intactos; V2 productiva, SQL16 ACTIVE, Apply adicional, pagos, stock real y Auto/Noche OFF.
