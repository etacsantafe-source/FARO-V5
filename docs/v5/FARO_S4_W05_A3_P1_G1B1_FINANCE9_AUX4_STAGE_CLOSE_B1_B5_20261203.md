# FARO V5 · G1B1 · Finance9/Auxiliary4: cierre de los owners de preparación
## B1 — Delta
Los B7 ya publicados cubren mount y health del cutover Finance9; no se repiten. Su runtime real llama FaroV5Finance9DevStagePreparation bajo el root FileDevRootLease. startUpgrade publica sólo INTENT antes del preparador; después de la verificación publica autorización. En migrateAuxiliaryOnCopy, los opens de Auxiliary3/4 sobre target usan close ordinario; una excepción cruda no llega tipada y el runtime de preparación no conserva el lease por sí solo. G1B requiere que tampoco se pueda soltar por incertidumbre de esta rama aislada.
## B2 — Reuso
Usar close verificado del propietario único, StoreCloseUnverified, terminalUnverifiedDevClose, useVerifiedStagedOwner y cuarentena de root ya existente. Mantener la copia de cinco DBs, fingerprint, pin y recibos; sin equivalente en V4.4. No crear un nuevo writer ni tocar la migración SQL16.
## B3 — Semántica
El preparador debe terminar cierre conocido de ambos owners de Auxiliary antes de force/check del target. Si body y close fallan, conservar ambas excepciones y recurso retenido. Ante incertidumbre de close en el preparador o su verificación, el runtime retiene exactamente el mismo root lease y deja el origen vigente y el INTENT sin autorización. No hacer rollback, admitir otra sesión ni transformar un fallo normal en cierre incierto. El test simula error de close tras un cierre real, no un fallo nativo. No cambiar el materializador legacy/F3 productivo (otro alcance/UID).
## B4 — Scope exact4
Unidad `S4_W05_A3_P1_G1B1_FINANCE9_AUX4_STAGE_CLOSE_DEV`:
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Finance9DevStagePreparation.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Finance9DevCutoverRuntime.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Auxiliary4DevCutoverRuntimeTest.kt`
- `.github/workflows/faro-v5-p1-g1b1-finance9-stage-close.yml`
CI JVM 24 casos: 7 StagePreparation + 10 Finance9 runtime + 6 Auxiliary4 runtime + 1 nuevo; regressions sólo de estas rutas afectadas. Caso nuevo verifica error raw tipado, pointer y bytes del origen intactos, journal/autorización no publicados y otro owner denegado; usar test seam interna y strict Linux fixture. Original XML, nombres y cero failures/errors/skipped.
## B5 — GO condicional
Tras Core revocation B7, guard documental y READY exact4. Si una etapa independiente requiere otra autoridad, STOP y revalidar. No cerrar G1B global ni avanzar G2–G5 por este corte. V2 productiva, SQL16 ACTIVE, Apply, pagos, stock real y Auto/Noche OFF, sin tocar main/V4.4.
