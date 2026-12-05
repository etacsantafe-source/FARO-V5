# FARO V5 — Endurecimiento diferencial post-Dot W05 · cierre H1–H4 DEV
Fecha: 2026-12-04. Unidad `S4_W05_POST_DOT_HARDENING_H1_H4_TEST_ONLY`. No habilita producción.

## B1 — Base certificada independiente
Dot cerró W05 A1+A2+A3 DEV aislado en `a18fb9729bcf1e5236083894a7584aeb28ffdb5f`, guardia final `47263721377` SUCCESS. A3D código `07f274ceffee26f04c4cd76b4f1b2dbb34eb2de7`, CI `47261633155` SUCCESS. ZIP original A3D, descargado y verificado independientemente: artifact `15807373014`, sha256 `149568eb2b75199b45a2905eca36ebade9b13e5a7912034aeeb246fc45de3697`, **24 casos / 0 fallos / 0 errores / 0 omitidos**: Android API35/font200 6, Linux mantenimiento 17 y JVM integral 1. SHA de XML respectivamente `de600ee7b39916a172a85ac5e628222e3bc763eecedcae088e31e16eb0210b20`, `de24d29a8ffce35e774998a1cae36d761123bedcb65bd2693d7858969e2c35f7`, `6f45fd0b9cbf4135543e4e55d433cdd3e4ae36d7c42e46f3dba4c9633f70c3de`. No se repitió A3D ni P1/P2 ni unidades A3A2–A3C0.

## B2–B5 — Alcance adversarial
Preauditoría `docs/v5/FARO_W05_POST_DOT_HARDENING_H1_H4_B1_B5_20261204.md`, blob `67672fe654fa689d81fc420dfa1fb819f54ff87b`, guardia `47269676027` SUCCESS. El primer READY `ce72f2a2` recibió guardia FAIL `47269800678` por valores de etapa B6/B7 incorrectos y NO permitió código. Se corrigieron a los valores exactos del gate en `c5ad43029da72a922859fe807371938980cd8dd1`, guardia `47269993947` SUCCESS. READY exact2 independiente y preflight del commit funcional verificados. Solo se añadieron tests JUnit y workflow; ningún host de producción se tocó.

## B6 — Ejecución TEST_ONLY
Código `3009634048b6c9d8e65f254edb6cff30ad81265e`; guardia del código `47270188069` COMPLETED SUCCESS; CI dirigida `47270188233` COMPLETED SUCCESS, SHA idéntico; artifact original `15810931788` descargado; ZIP sha256 `e4ecc990952d3edad41c3a25dd75d1773f2432b00ffa7f9674fa9e83e673102e` coincide con digest oficial. XML de test `TEST-ar.com.faro.v5.app.S4W05KitchenGlobalDevAcceptanceTest.xml` sha256 `76d100a86f9853a2f9c3363fb162a8183ed175116ff118d9896cb512b8330717`. Verificación independiente con ElementTree: 4 testcases identificados y sin fallos, errores ni skips.

## B7 — PASS 4/4 de endurecimiento post-Dot W05
- H1 `hardenW05H1AuthenticPredecessorPointerDoesNotOpenRecipeWriter`: el puntero predecessor auténtico no abre el escritor SQL16 y la proyección Reality/stock no cambia — PASS.
- H2 `hardenW05H2ForegroundRevokedAfterApprovalDoesNotCommitRecipe`: revocación tras aprobación bloquea commit; no receta/receipt nuevo — PASS.
- H3 `hardenW05H3ApprovedRecipeFromOldEpochCannotCrossIntoNewEpoch`: aprobación de epoch viejo no cruza al nuevo — PASS.
- H4 `hardenW05H4ForeignPrincipalCannotReplayApprovedRecipe`: otro principal no puede aplicar la revisión aprobada — PASS.
Los cuatro casos usan la cadena DEV original de cinco stores/SQL16, no mocks; comparan snapshots de Cocina y stock. **4/4 PASS, 0 failures/errors/skipped**. No reabren las 24 pruebas A3D; W05 permanece CLOSED DEV y ahora HARDENED en este alcance dirigido. No se detectó defecto productivo nuevo en H1–H4.

Gobernanza: permiso TEST_ONLY consumido, `status=BLOCKED`, rutas vacías; writer CAS GLOBAL liberar y verificar RELEASED epoch 3004 tras publicar checkpoint; guardia FINAL del SHA del cierre verificar en Actions posteriormente, nunca presumir antes de su ejecución. Se publicó `docs/v5/FARO_S4_W06_MULTI_OWNER_ATOMICITY_INTEGRAL_PRECOOK_B1_B5_20261204.md` como **READ_ONLY**; el guard inicial de esta publicación `47270920616` falló preflight porque la disposición B7 de la prueba W05 todavía no existía al publicar el plan (no una regresión de W06). El checkpoint final en BLOCKED debe pasar la guardia y cubrir el handoff. W06 B6/B7 NOT_RUN, sin READY; W07 y pagos BLOCKED. Android Moto G15 físico/TalkBack manual NOT_RUN; producción/V2/SQL16 ACTIVE, pagos, stock de usuario, Auto/Noche, APIs pagas OFF. Main y V4.4 intactos.
