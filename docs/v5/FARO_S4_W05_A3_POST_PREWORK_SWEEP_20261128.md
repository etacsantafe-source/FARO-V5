# FARO V5 — W05-A3 · barrido independiente posterior a B1–B5

Fecha 2026-11-28; HEAD base `1edf98852e3e53920cbe3c79a9ab059b294171cf`. **SWEEP documental, sin B6/B7 ni CI nuevas.**

## Qué se pudo adelantar sin Work
1. Se localizaron y vincularon diez preauditorías con rutas candidatas y riesgos negativos; no hace falta reabrir A2A–A2E.
2. Catálogo `v5/spec/generated/contract-baseline.tsv` @5653a975 confirma `recipe.save`, `recipe.delete`, `meal.plan`, `meal.cancel`, `prepared_food.mark_prepared`, `prepared_food.use`, `kitchen.period.preview`; **catálogo no implica implementado**. No cambio necesario al catálogo 180 para arrancar A3A0.
3. Se conserva un solo SQL16/FBS2v13 CANDIDATO para cocina evitando versiones/sql por cada subfunción, con puerta B5 real antes de implementación. No se puede certificar aún esquema ni codec sin B6/B7.
4. Se fijó A3B1 como puerta crítica: varios ingredientes en un solo commit/receipt; stock.consume individual por línea no basta. Necesita evidencia de transacción real y selección de sourceRef/purchase. Ante imposibilidad, STOP y reauditoría, no saga parcial.
5. Se fijó contrato de sobrantes: preview ESTIMADO ≠ sobrante REAL confirmado; prepared_food ledger ≠ stock de ingredientes. A3C0 no activa stock.receive ni transacción Finance.
6. UI Cocina solo subsección SmartCompra, no drawer/root nuevo; Android API35 font200, TalkBack según instrumentación, G15 NOT_RUN.
7. El puntero anterior de A2E conserva campos históricos stale de ensayo (`original_xml_cases_passed` 82 y `require_exact2` true): la evidencia final independiente 83/83 y exact4 en guardia/CI es la verdad; corregir sólo metadatos del puntero en este checkpoint documental, sin reabrir A2E.

## Pendientes que NO pueden anticiparse legítimamente
- Guardian documental sobre commit publicado; emitir READY solo A3A0 DESPUÉS de guardia SUCCESS y revisión preflight.
- Los futuros 9 READY dependen de B7 real de cada predecesora y revalidación de rutas/código/HEAD; no autorizarlos por anticipado.
- Compilación, SQL16, FBS2v13, Android API35, XML/APK, G15: **NOT_RUN_A3**. Un Work con permiso puede ejecutar B6/B7 por unidad, sin repetir certificados.
