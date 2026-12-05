# FARO V5 A3A1C4P — B7 RED_FIX1 por flag Gradle de variante

## B7 — RED_FIX1, NO PASS

Unidad S4_W05_A3A1C4P_REAL_COMMITTED_V13_SQL16_STAGED_LINEAGE_DEV. Preauditorías C4P/ C4 publicadas en d93484eb55975b31c86ecb4d765a5f3bdfe11221; guard 46209736025 SUCCESS. READY exact2 en 7f8e004f833cff6eba946d9b10c9da70c9348d53; guard READY 46209831755 SUCCESS. B6 código exact2 en 6db6e797d7379a7932c7ba7639b98cb53d98250b, writer RELEASED época 2326 y guard 46210034260 SUCCESS.

CI C4P 46210034346 FAILURE ANTES de compilar el código de la prueba: Gradle declaró Cannot locate tasks that match ':app:testV2CoreDevUnitTest'. Causa reproducible al comparar workflow A2E certificado: el workflow C4P omitió -PfaroW05AndroidTest=true, propiedad que habilita la variante de test de W05. No hay ningún test C4P ejecutado ni XML; no declarar 0/2 o 2/2, sino NOT_RUN por selección de tarea. El upload de XML falló consecuentemente por archivo inexistente.

RED_FIX1 permitido exclusivamente en .github/workflows/faro-v5-s4-w05-a3a1c4p-real-apply-v13-lineage.yml: añadir el argumento -PfaroW05AndroidTest=true al comando ./gradlew de C4P (sin cambiar el selector :app:testV2CoreDevUnitTest, las pruebas ni la semántica). Mantener ID de unidad, exact2 scope, parent READY y prueba de XML original (2 casos esperados). Si compila y falla la hipótesis de origen V13, auditar nuevo fallo real y no ocultarlo.

CI heredada A2E 46210034258 FAILURE por preflight exact4 de su permiso histórico al dispararse por el mismo archivo de tests; es una incompatibilidad de gating entre workflows de distintas unidades, no una ejecución fallida de A2E y no autoriza reabrir A2E. Repararla, si alguna vez se aborda, requiere unidad documental/permiso propios. No alterar A2E en este RED_FIX.

Actualizar last_code_review=RED_FIX sobre commit funcional 6db6e797d7379a7932c7ba7639b98cb53d98250b y conservar B1–B5 original, READY y exact2, para que el siguiente commit RED_FIX de la MISMA unidad pase preflight. Guardia documental SUCCESS antes del arreglo. SQL16 ACTIVE, cutover, pagos, stock real, V2 productiva y Auto/Noche OFF. C4J sin READY.
