# FARO V5 — A3A1C3B0 B7 RED_FIX · callbacks obligatorios SQL16

## B7 — RED_FIX (no PASS)
- Código B6 inicial: `58c0b54273b65a04ec3bb858c6f1fc6f9f819a25`, cinco rutas exactas, writer liberado epoch2295.
- Guardia `46203521448`: **SUCCESS**. Preflight exact5: PASS.
- CI dirigida `46203520780`: **FAILURE** en `:store:generation:compileKotlin`. No se ejecutaron tests, no existen XML originales de la suite y el uploader también falló por ausencia de archivos. No atribuir conteo PASS.
- Causa probada del log: `NO_VALUE_FOR_PARAMETER: requireExclusiveStage`, `FaroV5GenerationStoreGraph.kt:1803`. `RealityFinance9SealedReadPort.readTrustedSealedStage16` requiere callback explícito. Auditoría de las firmas SQL16 muestra las mismas precondiciones en los lectores Finance9 y Needs usados por `FaroV5Household13V10StagedReplay.kt`.

## Corrección acotada de la misma unidad
1. Grafo: `RealityFinance9SealedReadPort.readTrustedSealedStage16(reality) { ... }`, con verificación cerrada; el grafo ya exige staged sellado, pointer exacto y 5 stores en lectura.
2. Replay: pasar `rows.requireLogicalStage(stage, origin)` como `requireExclusiveStage` a Finance9 y Needs, sin inventar permiso.
3. Workflow dirigido: un RED_FIX cambia un subconjunto no vacío de las cinco rutas permitidas. Conservar cinco rutas en el permiso, comprobar cada ruta realmente modificada contra esa lista y ejecutar preflight de las rutas modificadas contra `HEAD^`; no exigir diff exact5 en RED_FIX.
4. Recompilar y ejecutar exactamente el mismo set dirigido (4 pruebas nuevas + 15 regresiones, conteo **esperado, no aprobado**). XML originales y artefacto verificados antes del próximo B7.

**No expandir B6**, no activar V2 productiva, Apply/stock, pagos, Auto/Noche, Android o cutover. Sin modificación de main/V4.4/S2. Permiso continúa READY únicamente para `S4_W05_A3A1C3B0_SQL16_FIVE_STORE_SEALED_READBACK_DEV` hasta nueva disposición final.
