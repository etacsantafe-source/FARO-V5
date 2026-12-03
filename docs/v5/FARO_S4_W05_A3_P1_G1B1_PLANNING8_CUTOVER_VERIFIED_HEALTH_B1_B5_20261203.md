# FARO V5 · G1B1 · Planning8 cutover con cierre verificado

## B1 — Delta comprobado
La variante real Core DEV instancia FaroV5V2Planning8DevHost bajo el root lease en openSession. Lo usa para promoción explícita o recovery durable. Su cutover abre un grafo temporal en cuatro ramas: health del destino, health del origen/rollback, preSwitch del STAGED y recuperación preSwitch con target visible. Se cierran vía use legado y las dos fronteras runCatching convierten excepciones a false. Así una incertidumbre podría disparar un rollback, abrir otra vez o perder la retención antes de que ValidatedGenerationActivation vea StoreCloseUnverified. Los otros selectores y F2 no usan estas dos fronteras.

## B2 — Reusar
El respectivo caller Core ya mantiene exactamente un root lease; no adquirir otro. Extraer un helper interno puro de clasificación causa/suppressed del FaroV5DevCutoverLeaseFence ya certificado; reutilizar éste y el cierre de grafo verificado sin adquirir otro FileChannel. Conservar exactamente la cuarentena en callers de la fence. El coordinador ya conoce StoreCloseUnverified y distingue error ordinario; no cambiar su contrato. V4.4 no tiene esta generación/variante. No repetir certificados de selector, Finance9 o F2.

## B3 — Frontera y opciones
Pasar al host existente la comprobación del propietario real; el cutover revalida antes y tras las inspecciones y antes de devolver health. Usar reopeners verificados para las cuatro ramas, incluyendo opt-in STAGED Planning8 y rollback activo V2 original. Conservar identidad de pointer, la comprobación certified anterior, journal y fases. Para error ordinario inspección falsa mantiene rollback previo; close incompleto/partial-open tipado, incluida causa/suppressed, se normaliza y propaga sin reentrada. El caller Core retiene/quarantines el owner que ya conserva el root. No habilitar otro host ni writes. El materializador de nuevo STAGED compartido con ClosedHousehold12 requiere su propia revisión: no mezclar este delta de cutover sobre target ya preparado con archive/replay y lifecycle distinto.

## B4 — Scope exact7 y aceptación
Unidad `S4_W05_A3_P1_G1B1_PLANNING8_CUTOVER_VERIFIED_HEALTH_DEV`:
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Planning8DevCutoverOwner.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5DevCutoverLeaseFence.kt`
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2Planning8DevHost.kt`
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevAuthority.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Planning8DevCutoverOwnerT2Test.kt`
- `.github/workflows/faro-v5-s3-a5-dev-host-reality8-directed.yml`

CI Java21 del owner: 4 regresiones reales existentes (promoción, crash/recovery, rollback ordinario, ABA/sin certificado) y 1 negativa nueva: fallo tipado anidado de health después de SWITCHED debe conservar pointer y journal SWITCHED, sin fence ni materialWritesAccepted, sin segundo intento; en fixture inyectado, no afirmar un crash nativo. No duplicar el job host de 8 regresiones activado por estos mismos paths: conservarlo, añadir ZIP XML original, y agregar en ese workflow un job separado y condicionado al token para los 5 tests del owner y preflight exact7. El JOB host conserva su opt-in v2CoreDev; sin suite global.

## B5 — GO condicional
Sólo después de Core API35 B7, guardia documental SUCCESS y READY independiente exacto. Si se pierde el lease del owner real, el flujo no puede continuar abriendo ni publicar nueva autoridad. G1B global, staging fresco compartido y G2–G5/P1 no cerrados por esta unidad. SQL16 ACTIVE, V2 productiva, Apply, pagos, stock real y Auto/Noche OFF. main/V4.4 intactos.
