# FARO V5 · G1B1 · cierre verificado del restore de base bajo archive DEV
## B1 — Delta
En la composición cerrada H12/H13, las rutas habilitadas de restore descienden a FaroV5Household11V8BaseReplay o FullStageReplay antes de sus readbacks. El base abre el grafo Finance9/Aux4 (ambos perfiles) para restaurar y recapturar y usa close legado. Catches de Base/Full y del método interno de FiveStoreStagedRestore pueden consumir una señal tipada o suprimida antes de que el root owner haga cuarentena. Los writers directos Reality9/H10/H11 en esos métodos trabajan sobre target STAGED bajo ese pin; aún hay opens sin tracking. No son pagos, compras reales ni origen activo.
## B2 — Reutilización
Continuar opt-in verifiedArchiveClose de los dos entrypoints H12/H13 ya certificados; reutilizar StoreCloseUnverified/terminalUnverifiedDevClose, closeVerifiedDev, tracker de Reality y fence existing. Mantener variantes X, auth del archive, bytes/ciphertext pin, schemas, gates y origen completo. Sin segundo writer; no hay contrato equivalente en V4.4.
## B3 — Solución
Pasar sólo el opt-in de la composición bajo lease hacia Base/Full y método interno del restaurador, mantener rutas legacy sin opt-in. Verificar close de grafos de restauración y recaptura, habilitar cleanup parcial verificado únicamente allí, y tipar cierre de los owners SQL de target en los cinco archivos ligados. Propagar la causa/cierre suprimido a través de todas las fronteras relevantes sin convertirla en retry/invalid archive. Fallos ordinarios conservan su resultado, no reintentar operaciones confirmadas. No declarar ya verificada la cobertura de cualquier restore externo ni activar SQL16.
## B4 — Exact14
Unidad `S4_W05_A3_P1_G1B1_CLOSED_ARCHIVE_ANCESTOR_RESTORE_CLOSE_DEV`:
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household11V8BaseReplay.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household11V8FullStageReplay.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5FiveStoreStagedRestore.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household12V9StagedReplay.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household13V10StagedReplay.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityFinance9StagedRowsRestorePort.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold10StagedRowsRestorePort.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold11ReceiptRowsPort.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold10StagedFilePort.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold11StagedFilePort.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household11V8BaseReplayTest.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household11V8Evidence2FullStageReplayTest.kt`
- `.github/workflows/faro-v5-p1-g1b1-archive-base-staged-close.yml`
CI 28 casos: Base 8+1, Full Evidence2 6+1, Full Evidence1 10, y 2 single-method positivos H12/H13. Negativas simuladas en hooks existentes: fallo de cierre anidado no se reduce a resultado genérico tras pasar por restaurador/base; después de migración full el puntero no cambia y no hay avance adicional. Conservar XML originales, exacta autoridad y selección. No afirmar falla nativa ni cobertura universal.
## B5 — GO condicional
Tras H14–H16 B7 y guardia documental, READY exact14 separado y preflight. Revalidar catches exactos y cierre conocido antes de permitir continuar. No cerrar G1B sin inventario final; no empezar G2–G5. SQL16 ACTIVE, V2 productiva, Apply, pagos, stock real y Auto/Noche OFF; main/V4.4 intactas.
