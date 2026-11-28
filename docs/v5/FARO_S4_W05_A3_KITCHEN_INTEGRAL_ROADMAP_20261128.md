# FARO V5 — W05-A3 · plan integral Cocina con B1–B5 pretrabajados (DEV aislado)

Fecha 2026-11-28. Baseline `1edf98852e3e53920cbe3c79a9ab059b294171cf`, A2E B7 83/83 PASS, no repetir A1 ni A2. **Este plan no ejecuta B6/B7 ni autoriza globalmente A3.**

## Alcance del producto
Cocina dentro de SmartCompra. Recetas humanas, ajuste exacto por comensales, lista de ingredientes, menú/planificación, faltantes/sobrantes estimados, confirmación humana de preparación que consume stock solamente si pasa Review/Apply, preparado y sobrante REAL sólo confirmados con recibos. No comprar/pagar/recibir/reservar/consumir por una planificación, fecha o IA. Autoridad Household única; Finanzas separada W06/W07, sin pagos.

## Evidencia certificada reutilizable
- `docs/v5/FARO_S4_W05_A2E_GLOBAL_B7_PASS_20261128.md` @a971a029; CI 46190187384 SUCCESS, XML 83/83, Android API35 font200, APK aislada. SQL15, FBS2v12, A2A-E cerrados DEV.
- `v5/spec/generated/contract-baseline.tsv` @5653a975: `recipe.save`, `recipe.delete`, `meal.plan`, `meal.cancel`, `kitchen.period.preview`, `prepared_food.mark_prepared`, `prepared_food.use`, `stock.consume` ya catalogados, pero algunos NO tienen ejecutores. No crear OperationId nuevo en la primera pasada.
- `docs/v5/FARO_S4_P05_FUNCTIONAL_PRODUCT_SPEC_20261113.md` @76eba232: S05, PF24 y PF25; P06 @c3473601 E06/UX26; P07 @97737bf4 G05; P08 @b94b3b56 W05; SQL15 schema @fd0b9508; consumption port @969b7ad4; A2E test real.

## Unidades y dependencia lineal para Work
1. **A3A0** — Modelos tipados y preview puro de recetas/comensales. Preauditoría `docs/v5/FARO_S4_W05_A3_A3A0_B1_B5_20261128.md`. Predecesor: W05-A2E global DEV PASS.
2. **A3A1A** — SQL16 STAGED para recetas, menú y eventos de preparado. Preauditoría `docs/v5/FARO_S4_W05_A3_A3A1A_B1_B5_20261128.md`. Predecesor: A3A0 B7 PASS; SQL15 ACTIVE intacto.
3. **A3A1B** — FBS2v13 canónico para cocina y cinco stores. Preauditoría `docs/v5/FARO_S4_W05_A3_A3A1B_B1_B5_20261128.md`. Predecesor: A3A1A B7 PASS.
4. **A3A1C** — Replay autenticado, readback y cutover SQL16 DEV. Preauditoría `docs/v5/FARO_S4_W05_A3_A3A1C_B1_B5_20261128.md`. Predecesor: A3A1B B7 PASS.
5. **A3A2** — CRUD de recetas y menús con review/Apply. Preauditoría `docs/v5/FARO_S4_W05_A3_A3A2_B1_B5_20261128.md`. Predecesor: A3A1C B7 PASS.
6. **A3B0** — Planificador de cocina y faltantes READ_ONLY sobre SQL16. Preauditoría `docs/v5/FARO_S4_W05_A3_A3B0_B1_B5_20261128.md`. Predecesor: A3A2 B7 PASS; A2D/E preservados.
7. **A3B1** — Confirmación de preparación y consumo multiingrediente ATÓMICO. Preauditoría `docs/v5/FARO_S4_W05_A3_A3B1_B1_B5_20261128.md`. Predecesor: A3B0 B7 PASS + prueba previa de transacción multi-line SQL16.
8. **A3C0** — Sobrantes reales y preparados sin crear stock fantasma. Preauditoría `docs/v5/FARO_S4_W05_A3_A3C0_B1_B5_20261128.md`. Predecesor: A3B1 B7 PASS.
9. **A3C1** — Cocina nativa accesible dentro de SmartCompra. Preauditoría `docs/v5/FARO_S4_W05_A3_A3C1_B1_B5_20261128.md`. Predecesor: A3C0 B7 PASS.
10. **A3D** — Aceptación global Cocina DEV y APK aislada. Preauditoría `docs/v5/FARO_S4_W05_A3_A3D_B1_B5_20261128.md`. Predecesor: A3C1 B7 PASS; todos A3 subunidades B7.

## Reglas de composición
- SQL16 + FBS2v13 = DISEÑO CANDIDATO. Work debe verificar conflictividad, extensibilidad de tablas/referencias, sealed snapshot, 5 stores y journal ANTES de elegir migración. Si hay choque o falta ruta, publicar delta y STOP, nunca omitir backup/restauración.
- `stock.consume` actual exige `sourceRef` de recepción/compra válida y reserva no consumida directamente. A3 debe repartir fuentes por lotes y no deducir equivalencias de unidad; ingredientes insuficientes bloquean toda preparación.
- Atómico de verdad: toda la receta confirmada y sus consumos en UN único COMMITTED/receipt en Reality; prohibidas N llamadas Apply separadas y commit parcial si ingrediente falla. No reutilizar ticket COMPLETED artificial de test como evidencia.
- `prepared_food.mark_prepared` no autoriza rellenar stock de ingredientes; `prepared_food.use` sólo baja saldo del alimento preparado si ledger verificable. Sobrantes estimados no son existencias reales. No automatizar caducidad ni tareas.
- Cada ruta B6 requiere un READY propio, revisión de B1–B5 contra HEAD vivo, guard, writer CAS, B7 de predecessor; no emitir permiso global. Las preauditorías de unidades futuras deben actualizarse si la arquitectura cambia.
- Si el trabajo no cabe en sesión de Work, terminar tantas unidades consecutivas con B7 real como sea viable, liberar writer y emitir handoff para retomar, sin perder crédito repitiendo B1–B5 válidos.

## Aceptación y no-alcances
PF24: preview/plan jamás consume. PF25: insuficiencia→cero mutaciones. Tests reales: compra 10, recibir 7, faltar 3, reservar, menú, receta, rechazo faltantes, preparar multifuente y multiingrediente con commit atómico, preparado y sobrante confirmados, Undo, reinicio, FBS2v13, ABA/revocation/UNKNOWN. CI por SHA con XML original, Android API35 fuente200, APK aislada identidad sin Internet; G15 físico NOT_RUN. W05 global se certifica únicamente con B7 global A3D y revisión independiente de alcance.
