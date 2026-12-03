# FARO V5 · G1B1 · H12/H13 archive bajo lease existente

## B1 — Delta de guardias físicas
Las composiciones H12/H13 cerradas ya excluyen a competidores mediante FaroV5DevCutoverLeaseFence. FBS2v9 y FBS2v10 abren materializaciones temporales a través de sus replay owners. En capture, ambos usan graph.use legado, que puede ocultar el fallo de close de alguno de los cinco owners. En restoreUnderLease, catches internos y externos pueden traducir una incertidumbre tipada/suprimida a errores recuperables de archive o de pausa. ClosedHousehold12 abre además un grafo H12 para verificar Apply asentado y owners individuales auxiliar/comercial durante stage. Su outer fence ya puede retener el root si la señal llega tipada. Son fronteras distintas a los cutovers certificados. El motor FBS2 legacy y las ramas H14–H16 tienen contratos más amplios y no quedan certificados aquí.

## B2 — Reutilización
Reusar StoreCloseUnverified normalizado sobre cause/suppressed, closeVerifiedDev, useVerifiedStagedOwner y guardia del lease actual. Mantener validación de formato/authentication, fichero pin, full pointer, origen sin cambios y semántica legacy cuando no se pidió el modo aislado. V4.4 no aporta esta familia de archivers.

## B3 — Implementación acotada
Opt-in para los actuales callers cerrados de v9/v10, y tránsito v10->v9 en esa misma operación. Propagar la bandera de cierre parcial a los openers H12/H13, probar liveness inmediatamente alrededor del grafo y verificar cierre antes de devolver projection. El restore no interpreta cierre incierto como un error recuperable: normaliza y propaga ambas fronteras hasta el leaseFence.checked original; resto de errores mantiene resultados previos. En ClosedHousehold12 tipar close de auxiliar/comercial y verificar el grafo asentado, sin conceder write o aceptar otra versión. No cambiar ramas H14/H15/H16 ni el contenido de los backups. Seguir inventariando migradores directos/base legacy antes del cierre global.

## B4 — Exact10 y pruebas
Unidad `S4_W05_A3_P1_G1B1_H12_H13_ARCHIVE_VERIFIED_CLOSE_DEV`:
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household12V9StagedReplay.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household13V10StagedReplay.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household12Evidence2DevJournaledCutover.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household13Evidence2DevJournaledCutover.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5ClosedHousehold12DevMaintenance.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household12V9StagedReplayTest.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household13V10StagedReplayTest.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5ClosedHousehold12DevMaintenanceTest.kt`
- `.github/workflows/faro-v5-p1-g1b1-h12h13-archive-close.yml`
Originales dirigidos de replay H12 y H13, composición cerrada y regresiones reales de cutover H12/H13 si sus dos callers cambian. Agregar al menos una negativa simulada de close por cada tránsito v9/v10, que no se convierta en Blocked genérico, y negativa de cuarentena en composición bajo lease (otro owner no puede entrar). Mantener errores ordinarios y autenticación. No afirmar crash nativo por test simulado.

## B5 — GO condicional
Sólo tras B7 del stage que habilita el helper compartido, guard documental SUCCESS, READY exacto y preflight. Revalidar seams y casos originales antes de READY. NO-GO para G1B global y G2+ hasta inventario/aceptación. No habilitar SQL16 ACTIVE, V2 productiva, Apply adicional, pagos, stock real, Auto/Noche; no tocar main/V4.4.
