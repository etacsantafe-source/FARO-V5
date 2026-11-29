# FARO V5 — A3A1C3B2 · B7 RED_FIX1 fixture append-only (CI real)

## B7 — RED_FIX, NO PASS

Unidad: `S4_W05_A3A1C3B2_V13_SQL16_AUTHENTICATED_PRECUTOVER_READBACK_DEV`.
Código exact3 `51ff623eacd100597d996dbf98d1da0c2a20011a` sobre permiso READY `cebe71a1b4979524eec8685b553811c9e6b61ddc`, B1–B5 blob `1afd6d3780daff41684f0369b247032df598391f`. Guardia protocolo `46207297814` SUCCESS.

CI dirigida `46207297881`: **FAILURE**, compilación Kotlin y test Kotlin COMPLETADAS; suite `FaroV5Household16PreCutoverReadbackTest` ejecutó **9 casos, 8 exitosos, 1 fallido**. No declarar PASS ni alterar/reescribir XML original. Artefacto JUnit original de corrida fallida id `15287593489`, ZIP digest `0a7aecf3a7c8cae34ca525c4d54216a5af224a1918bb18677e8f67753cd7571c`.

Falla acotada: `kitchenDriftDoesNotRepairDuringReadOnlyInspection()`, línea 341 del test, `androidx.sqlite.SQLiteException` emitida por `UPDATE household_kitchen_recipe_revision SET title=...`. La tabla SQL16 tiene el trigger `household_kitchen_recipe_revision_update_guard` (`RealityHousehold16KitchenSchema.kt`, bucle de triggers UPDATE/DELETE) que impide mutaciones de historial inmutable. El fallo ocurre al preparar el estado adversarial, no demuestra defecto en la ruta de readback. El resto de 8 casos se completaron.

**Corrección única, B6 RED_FIX mismo permiso exact3:** modificar SOLO `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16PreCutoverReadbackTest.kt`. Para simular corrupción por un adversario externo sin degradar la definición final de SQL16, leer el SQL original del trigger `household_kitchen_recipe_revision_update_guard` desde `sqlite_master`; dentro del fixture abrir la DB, quitar temporalmente el trigger, mutar el título de una única receta y restablecer exactamente el mismo SQL original del trigger; checkpoint WAL; comprobar que la inspección original V13 rechaza semántica divergente, no repara y no modifica bytes. Esta maniobra es exclusiva del fixture de test, jamás del código de producción ni API. Ante segundo fallo, revisar hipótesis y contrato B5 en lugar de ensayo ciego.

El permiso READY de C3B2 permanece limitado a sus tres rutas y conserva B1–B5. Actualizar `last_code_review` a `RED_FIX` de `51ff623eacd100597d996dbf98d1da0c2a20011a` con evidencia de este documento, como exige el gate para otro commit funcional **de la misma unidad**. No habilitar C4, SQL16 ACTIVE, cutover, V2 productiva, stock real, pagos, Auto/Noche o G15. Writer RELEASED entre commits/CI. El siguiente resultado debe certificarse con nuevo SHA, guard y XML originales.