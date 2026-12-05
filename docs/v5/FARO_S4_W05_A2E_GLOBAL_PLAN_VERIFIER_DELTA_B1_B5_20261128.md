# FARO V5 — W05-A2E global · delta de preauditoría B1–B5 / trusted plan verifier

2026-11-28. Unidad **S4_W05_A2E_GLOBAL_INVENTORY_DEV_ACCEPTANCE**. Este documento **NO rehace** B1–B5 certificados en `FARO_S4_W05_A2E_GLOBAL_INVENTORY_DEV_ACCEPTANCE_B1_B5_20261128.md` (e0bfcb06) y `FARO_S4_W05_A2E_GLOBAL_B1_B5_DELTA_AFTER_A2E0_20261128.md` (3a0ee6aa): únicamente revisa el **nuevo par de rutas** habilitado por planes COMMITTED reales de compra y recepción.

## B1 — Inventario y evidencia

- CI real `46188896211`, SHA `7cd89f8bf645ad633cf3ad6e54833454ffb4bfb2`, guardia `46188896201` SUCCESS: 82/83 JVM PASS pero fallo único en captura FBS2v9 al leer Workspace con planes COMMITTED y `planEnvelopeVerifier` deny-all; XML y stack en B7 RED_FIX6.
- La ruta de captura `FaroV5Household12V9StagedReplay` tiene un parámetro `planVerifier: PreparedPlanEnvelopeVerificationPort? = null`; lo mismo los replay SQL13/14/15. El test no lo pasó, causando denegación correcta. Se requiere usar `CanonicalPreparedPlanEnvelopeVerifier` explícitamente.
- La ruta `FaroV5Household15PreCutoverReadback.kt` necesita parámetro `planVerifier` opcional (null por defecto) para usar sus dos replays semánticos. La ruta `FaroV5Household15Evidence2DevJournaledCutover.kt` ya recibe ese parámetro y debe reenviarlo a `verifyOnly`.

## B2 — Comparación con autoridad durable V4.4 / V5

- Se preserva AtomicApply con receipts COMMITTED, CAS/Undo, reloj y pointer; no se recodifican transacciones.
- Nunca aceptar plan oculto, mal formado o con envelope inconsistente. El fallback deny-all de Workspace **se conserva por defecto**. Solo abrir el Stage/Backup con el verificador canónico confiable preexistente y consentido por el owner.
- No crear otro store ni autorizar V2 productiva.

## B3 — Contratos y verificación de diseño

- `ConversationWorkspaceStore.readBackupSnapshot` exige `planEnvelopeVerifier.verify(bytes,fingerprint)` antes de entregar el backup, incluso con receipts existentes. Este comportamiento es invariantes deliberadas de V5, no un bug que se deba debilitar.
- `FaroV5GenerationStoreGraph.openValidatedV2Internal` usa `openExistingWithPlanVerifier` solo si recibe verificador explícito, sino `openExisting` deny-all. Usar ese contrato y las firmas internas ya existentes de replayers/cutovers; no hay API paga ni dependencia externa.
- Verificar que el pre-cutover no construya verificador propio ni permita bypass semántico. Mantener quiescence, no links, WAL sellado y fingerprint.

## B4 — Solución acotada

1. Test `v5/app/src/test/kotlin/ar/com/faro/v5/app/S4W05InventoryGlobalDevAcceptanceTest.kt`: importar `CanonicalPreparedPlanEnvelopeVerifier`; pasar `planVerifier = CanonicalPreparedPlanEnvelopeVerifier` en capturador SQL12, replay SQL13/14/15, y cutovers SQL13/14/15, y precutover SQL15.
2. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household15PreCutoverReadback.kt`: añadir parámetro opcional `planVerifier: PreparedPlanEnvelopeVerificationPort? = null` al final del constructor, e inyectarlo en los dos replayers `mapper` y `semantic`, manteniendo null default, sin cambiar la verificación de valores.
3. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household15Evidence2DevJournaledCutover.kt`: pasar `planVerifier` que ya guarda el cutover al constructor de precutover en `verifyOnly`. No cambiar autorización, estado, tickets, fases ni semánticas.
4. Workflow `.github/workflows/faro-v5-s4-w05-a2e-global-inventory-acceptance.yml`: conserva 83 XML esperados y suites de compra/recepción existentes; en caso de necesitar test adversarial extra, mantener mismo SHA y recuento explícito.
- **Permiso futuro EXACT4** solo esas cuatro rutas; preflight HEAD/parent y guardia de este delta antes de cualquier B6. No escribir hasta READY.

## B5 — Auditoría adversarial y STOP

- Verificador omitido: **denegar** backup con plan de Workspace, tanto por graph como por precutover; no conceder permisos implícitos, mantener `null` como deny-all. Verificador explícito con envelope alterado/fingerprint equivocado: denegar.
- Plan COMMITTED auténtico: conservar plan envelope, Workspace receipts y Reality purchases10/receipts7 desde el mismo origen y continuidad SQL12→13→14→15, con UI física7/pending3/Undo/release.
- Crash/ABA, principal distinto, redacción, escala de fuente200 y raíz cerrada deben permanecer; no ampliar capa de interfaz ni modificar comportamiento productivo.
- Revisión post-implementación: guardar SHA/guardia, CI Android35, 83 JUnit originales sin fallos/errores/skip y APK aislada con SHA256. Si cualquier requisito falla, B7 RED_FIX nuevo, no PASS global.
- V2 productiva, stock real, pagos, Auto/Noche, cloud egress y APIs pagas OFF. Moto G15 NOT_RUN.

Frontera: B1–B5 **delta documental**, no abre implementación de otra unidad ni reescribe S1–S3 o W1–W4.
