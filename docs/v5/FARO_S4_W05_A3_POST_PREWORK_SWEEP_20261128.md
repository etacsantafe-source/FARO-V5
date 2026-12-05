# FARO V5 — W05-A3 · barrido independiente posterior a B1–B5

Fecha 2026-11-28; HEAD base `1edf98852e3e53920cbe3c79a9ab059b294171cf`. **SWEEP documental, sin B6/B7 ni CI nuevas.**

## Qué se pudo adelantar sin Work
1. Se localizaron y vincularon diez preauditorías con rutas candidatas y riesgos negativos; no hace falta reabrir A2A–A2E.
2. Catálogo `v5/spec/generated/contract-baseline.tsv` @5653a975 confirma `recipe.save`, `recipe.delete`, `meal.plan`, `meal.cancel`, `prepared_food.mark_prepared`, `prepared_food.use`, `kitchen.period.preview`; **catálogo no implica implementado**. No cambio necesario al catálogo 180 para arrancar A3A0.
3. Se conserva un solo SQL16/FBS2v13 CANDIDATO para cocina evitando versiones/sql por cada subfunción, con puerta B5 real antes de implementación. No se puede certificar aún esquema ni codec sin B6/B7.
4. Se fijó A3B1 como puerta crítica: varios ingredientes en un solo commit/receipt; stock.consume individual por línea no basta. Necesita evidencia de transacción real y selección de sourceRef/purchase. Ante imposibilidad, STOP y reauditoría, no saga parcial.
5. Se fijó contrato de sobrantes: preview ESTIMADO ≠ sobrante REAL confirmado; prepared_food ledger ≠ stock de ingredientes. A3C0 no activa stock.receive ni transacción Finance.
6. UI Cocina solo subsección SmartCompra, no drawer/root nuevo; Android API35 font200, TalkBack según instrumentación, G15 NOT_RUN.
7. **Corrección documental del barrido:** los campos de ensayo `original_xml_cases_passed=82` y `require_exact2=true` pertenecían al **permiso consumido de A2E**, NO al puntero. El puntero vigente ya acredita A2E 83/83; el nuevo permiso A3A0 no arrastra metadatos del ensayo anterior. La verdad final es CI 46190187384 SUCCESS y B7 A2E 83/83 exact4; NO reabrir A2E ni modificar su código.

## Pendientes que NO pueden anticiparse legítimamente
- Guardian documental sobre commit publicado; emitir READY solo A3A0 DESPUÉS de guardia SUCCESS y revisión preflight.
- Los futuros 9 READY dependen de B7 real de cada predecesora y revalidación de rutas/código/HEAD; no autorizarlos por anticipado.
- Compilación, SQL16, FBS2v13, Android API35, XML/APK, G15: **NOT_RUN_A3**. Un Work con permiso puede ejecutar B6/B7 por unidad, sin repetir certificados.

## Verificación posterior al permiso A3A0
- HEAD base del barrido final `c64964ae608ba97c5347c59bcc80bad286c0a369`; guardias documentales `46194108722` SUCCESS y READY `46194205332` SUCCESS.
- 10/10 documentos de unidad contienen B1–B5, B6/B7 A3 NOT_RUN. A3A0 READY exact3; las otras 9 sin READY y sin código; no ampliar rutas.
- B7 A2E PASS preservado, último code `6b4fcbadf179b04a7d9b97ca5f84dfed11950eb3`, sin cambios de funcionalidad. Writer liberado al finalizar corrección y verificado por CAS.
