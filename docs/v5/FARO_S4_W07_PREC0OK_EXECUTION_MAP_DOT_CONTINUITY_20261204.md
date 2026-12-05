# FARO V5 — W07 precook diferencial y continuidad de Dot (DOC_ONLY)
Fecha 2026-12-04. Base `e1d56116cf18d1832784bfb6978b88aeb02eeb3d`. **No constituye B1–B5 completos, READY, autorización funcional ni prueba W07**. El owner único de escritor, 7 bloques y permisos mantienen prioridad.

## Misión real
W07 — opción A aprobada de producto (P07 H-P07-01): una confirmación humana, dos autoridades Household/Finance, entrada Chat/SmartCompra idempotente, mutaciones atómicas entre compra y hecho financiero en DEV. **W06 ya certificó núcleo de atomicidad Household/Finance DEV**; NO repetir sus 20 filas de evidencia salvo diferencial real ni extenderlas a Android/producción sin pruebas nuevas.

Fuentes de verdad: `AGENTS.md`, `FARO_CONTINUITY_POINTER.json`, `FARO_PROTOCOL_WORK_PERMIT.json`, `FARO_S4_W06_GLOBAL_B7_FINAL_DEV_20261204.md`, `FARO_S4_W06_POSTCLOSE_HARDENING_INDEPENDENT_AUDIT_20261204.md`, `FARO_S4_P07_PAYMENT_PROMOTIONS_FINAL_DELTA_20261113.md` (D01–D12, C01–C08, PX01–PX18), `FARO_S4_P08_W00_W11_B1_B5_20261115.md` sección 9. Validar HEAD y blobs antes de usar cualquier antecedente antiguo de P07/P08.

## Inventario confirmado en árbol de HEAD (NO rutas autorizadas)
- Reuso W06: `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevW06PinnedHost.kt`, `Sql16DevW06CanonicalReview.kt`, `Sql16DevW06Intake.kt`; `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16PinnedCore.kt`, `RealityW06Sql16AtomicAdmission.kt`, `RealityW06Sql16ReviewedApply.kt`, `RealityStore.kt`.
- Comercio existente: `v5/app/src/main/kotlin/ar/com/faro/v5/app/S4W04ObservedPromotionScenario.kt`, `S4W04ObservedCartBudget.kt`, `S4W04CommercialPreReviewEnvelope.kt`, `S4W04CommercialReviewPresentation.kt`, `S4W04DeferredCommercialBenefitNotes.kt`.
- Finance existente: `v5/owner/finance/src/main/kotlin/ar/com/faro/v5/owner/finance/api/FinanceEntryRecord.kt`, `FinanceCommitmentCreate.kt`, `FinanceCommitmentPayment.kt`; permiso de cuenta y owner siguen independientes.
- Los archivos aquí son **puntos de lectura para investigar**, no permiso de escritura. Dot debe precisar rutas literales reales por paquete tras B5; máximo 20, sin globs ni permisos heredados.

## Cola propuesta, dependencias y decisión
| Paquete | Objetivo/entregable verificable | Bloqueo/aceptación |
| --- | --- | --- |
| W07-A · Contrato económico | Diferenciar precio base, descuento inmediato, reintegro condicionado y moneda; conservar procedencia y asOf. Contrato input/output sin movimientos reales. | B1–B5 diferencial; C01/C02/C04/PX01/PX02/PX04/PX05/PX14/PX17; fuente faltante no se inventa |
| W07-B · Review compuesta | Una review canónica que muestre compra comercial, cuenta/medio Finance permitido y condiciones de promociones; invalidación ante cambio de precio, elegibilidad, cuenta o epoch. | Reusa W06 review; C05/C07/PX06/PX07/PX13; idempotencia Chat/SmartCompra y grants independientes |
| W07-C · Registro contado DEV | Aplicar monto exacto rebajado confirmado en mismo COMMIT W06 sin mover stock; rechazo de multicuenta no autorizada. | Depende A+B. C01/C05/C06/C08/PX07/PX08/PX09/PX10/PX11/PX15; evidencia real SQL/receipt/recovery |
| W07-D · Financiación y beneficio diferido | Reintegro futuro ESTIMADO, cuotas/obligaciones tipadas, reversa trazable y deduplicación contable; no sumarlos a REAL sin hecho. | Depende A+B y lo aplicable de C. C02/C03/PX02/PX03/PX14/PX16/PX18; STOP si capacidades o permisos Finance insuficientes |
| W07-E · Aceptación integral DEV | Consolidar negativos, afectadas y originales por SHA; UX accesible y Android CI sólo si ámbito autorizado. | Depende A–D; no reclamar prueba física Moto G15 ni activar V2 productiva, pagos bancarios ni stock real |

La cola es **propuesta**, no se debe etiquetar A–E DONE ni asumir que se necesitan cinco nuevos paquetes si el análisis demuestra menos delta. Preferir agrupación coherente (máx. 20 rutas literales) y una CI con los tests nuevos+afectados de cada paquete, tal como regula `FARO_PACKAGE_PRODUCTION_PILOT_V1_20261201.md`; no cambiar el gate.

## Plan de preparación ya reutilizado
- C01: precio 100000 con descuento inmediato 20% → egreso REAL 80000 solo ante pago confirmado.
- C02: pago 100000 con reintegro estimado 20000 → egreso REAL 100000; reintegro no REAL hasta acreditación.
- C03: compra 120000 en tres cuotas → obligación/cronograma, no egreso de contado y luego triple débito.
- C04/C08: promoción vencida / medio inelegible / doble cuenta sin contrato → denegación sin escritura.
- C05/C06/C07: dos intakes, una identidad/receipt; compra pagada no recibe stock; presupuesto no genera asiento.
- Reusar las pruebas W06 solo como infraestructura: tests de semántica W07 deberán ser nuevos. Android físico G15 continúa NOT_RUN.

## Rutina autónoma recomendada para Dot sin suprimir controles
1. Al retomar: consultar HEAD/branch, `AGENTS.md`, pointer, permiso exacto, writer CAS remoto y últimas guardias/CI del SHA real. Si cambia HEAD, reconciliar; no repetir B7 cerrado.
2. Poseer **misión W07 completa**, no sólo una unidad. Preparar en READ_ONLY las B1–B5 diferenciales de A/B y, si posible, de C/D como una matriz coherente, sin adjudicar un GO hasta verificar B5.
3. Para cada paquete con B5 GO: guardia preauditoría → READY independiente exact paths → preflight → CAS writer → código B6 → liberar writer antes de CI → CI/XML originales/B7 → checkpoint. Seguir con siguiente paquete **dentro del trabajo autorizado y sujeto a límites del producto**.
4. Durante una CI en curso (writer RELEASED), investigar preauditoría del siguiente paquete READ_ONLY; evitar una nueva adquisición del writer sólo para informar actividad.
5. Observabilidad: GitHub es fuente primaria. `writer=HELD` significa exclusión de escritura, NO equivale a ejecución de pruebas; CI queued/in_progress significa verificación; `READY` solo permiso, no código. Un commit sin CI activa y writer RELEASED puede significar pausa; no inventar actividad.
6. En cada hito actualizar puntero (paquete, último código/B7, next, bloqueos, writer) en los commits documentales necesarios **sin multiplicar commits administrativos por subcaso**. Enviar al usuario un resumen cuando cierre un paquete o exista bloqueo real, no cada paso.
7. Ante bloqueo real, STOP del alcance inseguro pero continuar con análisis READ_ONLY de alternativas independientes; sólo pedir intervención para cambios de política humana, permisos no existentes, cuotas del producto, credenciales o acciones que requieran aprobación. No prometer trabajo perpetuo: Dot puede suspenderse por límites/sistemas.
8. Prohibido saltar guardia, emitir READY ficticio, retener writer durante CI, permitir pagos/banco, activar V2 productiva, Auto/Noche o servicios pagos. No delegar a Work/Codex salvo autorización nueva del usuario.

## Estado de salida de esta preparación
W07 **READ_ONLY / BLOCKED**; este archivo NO marca ningún B1–B5 como verificado; B6/B7 W07 NOT_RUN. La primera acción de Dot es transformar la matriz en B1–B5 de paquete A (o un A+B integral con dependencia justificada), verificar evidencias/rutas/guardia y obtener READY separado antes de código. El presente checkpoint es sólo DOC_ONLY.
