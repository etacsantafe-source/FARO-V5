# FARO V5 · PRODUCT FIRST F2 · P0-03 Finanzas lectura / P0-04 Finanzas operación · B1–B5 diferencial
Fecha: 2026-12-08 (Argentina). Unidad documental: `S4_PRODUCT_FIRST_F2_P0_FINANCE_PREAUDIT_20261208`.
**PREAUDIT_DOCUMENTED_NO_READY:** no se implementa nada, no CI nueva, no pruebas físicas, no permisos READY ni modificaciones de bases o del teléfono. Baseline HEAD `14d0631c675c0fccf54e2bdb6787d80c102fbd47`.

## B1 — Código y evidencia del mismo dominio, con límites correctos
- Requisitos humanos: P05 F02–F07 y C01; P06 U03/U04/U06, UX13–UX21/24/29/30; P00-D11/D12/D13 y ownership P07. P05/P06 son contratos, no tests ejecutados.
- W01 Finance GLOBAL DEV `6b4bf55ad002e50287fcad5616fcc5c6d6b72f0f`: [B7 W01](FARO_S4_W01_FINANCE_B7_GLOBAL_PASS_20261118.md) CI `44391048218` SUCCESS, XML Android 1/1, F02–F06 alta, ingreso/egreso, transferencia indivisible, deuda/compromisos/pago y presupuesto en variantes aisladas.
- W06 `d17dc438f59fc8592928eba9bc2b5e2afb868e7e` CI `47430932186` 20/20 demuestra atomicidad Household/Finance, recuperación/Undo; W07 `cff7a5e924bec91e9001d4e4e962d07b4ee45448` CI `47454060364` 25 escenarios nuevos + 10 anteriores: compra/pago internos coherentes. NO reabrir para cambiar la pantalla.
- W08 `b5dacf90ae7e8f7022c94ca0a5fcd056a0253b28`, [B7 W08](FARO_S4_W08_GLOBAL_B7_FINAL_DEV_20261204.md), CI `47470859516`, 16/16: 12 meses M-6..M+5, gráfico/lectura API35 a fuente 200%, obligaciones M+7/M+12/M+36, signos y monedas separadas. No sustituye TalkBack hablado ni producto G15.
- W10H `b8dac186647138c0f4fec21c11d8d3a97392f38e` CI `47538287146`, 1/1: expansión, revalidación y targets; W10Q `906f1ac182e248f97a9c03bd6b2d57cd5f72d254` CI `47574579443`, 1/1: 4 receipts dueños distintos en copia sintética, presupuesto Finance (NO movimiento monetario), rotación, redacción y relectura.
- W11-A APK66 `b94a8cf942f3d7a2f5108c122d82c7f65e841340` CI `47606666930` API35 4/4, aún no G15 end-to-end. Sesión G15 previa: lectura Finanzas parcial 2/6 y Review observado; Apply/recibo INCERTO, no reintentar ni limpiar.
- HEAD vivo `v5/app/src/w01FinanceDev/kotlin/ar/com/faro/v5/app/FaroV5W01FinanceDevActivities.kt` @blob `12f606a17012011de4384f1cb177bd59e1003869`: `FaroV5W01FinanceDevLauncherActivity` abre pantalla nativa separada `FaroV5W01FinanceReadDevActivity`; handoff en memoria sólo una vez, vida máxima 10 s, ligado a misma app/sesión y no restaurable por Intent.
- HEAD vivo `v5/app/src/w01FinanceDev/kotlin/ar/com/faro/v5/app/FaroV5W08FinancePanel.kt` @blob `5f5d502fc0a051d77677e32e5c2eccfe9a43a859`: control nativo de proyección con selector de moneda/cuenta, offsets, lectura admitida; `Sin dato` cuando falta valor; no convertir esta UI DEV en implementación final de P06 sin revisión.
- HEAD vivo `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/S4W01F2FinanceSessionActions.kt` @blob `e01046c8fce11bab58d5bea2b9c7459f2e46768f`: usa Workspace activo, Review pendiente, `Approve`→`executeAfterExplicitConfirmation`; `receipts()` concilia COMMITTED-only en estados APPLYING/RECOVERING_UNKNOWN y verifica recibo canónico. Si no hay conversación activa genera una nueva `w01-finance-*`. Esta última posibilidad exige test de contexto al pasar del Chat común, sin llamarla bug por defecto.
- HEAD vivo `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W10SyntheticFinanceView.kt` (panel de controles sintéticos W10) no permite deducir un lector Finance productivo. `v5/app/build.gradle.kts` @blob `19ef50184fddc2e0743f7adafd4ba5588d799e99` define variantes separadas `v2CoreDev`, `w01FinanceDev` y W11 companion; no mezclar raíces ni firmantes.

## B2 — Comparación V4.4/V5 y reaprovechamiento
- La UI de Finanzas V4.4 (P02 L04–L06/P03 R04–R06) sí tenía horizonte y presentaciones financieras; se usa sólo como semántica histórica y comparación visual, NO código de runtime, datos ni cutover.
- W01 ya resolvió invariantes de operación del dueño Finance. W08 hizo motor/lectura, W10 expansión e integración sintética. **Falta coser estos elementos en el host Chat-first con permisos explícitos por cada lectura/escritura y mostrar el layout P06**, no reescribir Reality/Finance9/SQL16.
- Bifurcación deliberada: P0-03 es solo lectura; P0-04 admite Review/Apply únicamente con permiso propio. Mostrar Finance en Inicio no hereda autoridad de gasto. El objeto Evidence de precio/estimado no es saldo ni dinero disponible.

## B3 — Investigación externa verificable, comparativa, sin adoptar dependencias
- [Android offline-first](https://developer.android.com/topic/architecture/data-layer/offline-first): fuente local canónica para funcionalidad crítica sin red. **USAR criterio**, ya cumplido por Finance9/Reality; no introducir sincronización/servidor automático.
- [Android data layer](https://developer.android.com/topic/architecture/data-layer): UI consume fuente de verdad detrás de puertos/repositorios. **ADAPTAR** separación presentación/owner; no crear un segundo ledger en Compose.
- [Actual Budget — Starting Fresh](https://actualbudget.org/docs/getting-started/starting-fresh/): alta de cuentas, saldos de apertura y conciliación como patrón de claridad humana. **REFERENCIA**; no copiar su código, importaciones ni asumir que cuotas programadas significan pago confirmado.
- [Actual Budget — Envelope Budgeting](https://actualbudget.org/docs/getting-started/envelope-budgeting/): presupuesto por categoría y transacciones como referencia. **REFERENCIA**; FARO mantiene REAL/COMPROMETIDO/ESTIMADO, monedas segregadas y contrato propio.
- Alternativa A conservar panel nativo W01 separado en la UX final: **USAR sólo como puente si se prueba continuidad de contexto/autoridad; no asumir paridad de diseño**. Alternativa B adaptar datos/modelo W08 y puertos W01 a presentación única Compose por owner: **PREFERIDA CONDICIONAL** tras diseño/admisión, sin reducir seguridad. Alternativa C migrar todas las bases/owners a un nuevo gráfico/DB para facilitar UI: **DESCARTAR** por duplicación. Alternativa D mostrar cifras sintéticas sin consentimiento y botón Apply invisible: **RECHAZAR**.

## B4 — Dos cortes y contratos de UX (sin implementación)
### P0-03 Finanzas READ-ONLY (prioridad tras Chat/Inicio)
1. Cuenta/moneda/asOf/estado confirmado, sin ARS+USD nominal. El usuario puede leer a través de grant Finance real y revocable; faltan fuentes → `NO_AUTORIZADO`/`PARCIAL`/`SIN_DATOS`, nunca saldo falso.
2. Tres bloques aprobados: (I) gráfico de 12 meses (seis pasados+M0+cinco futuros) con cero visible siempre, parte negativa roja sólo bajo cero, trazo/etiqueta REAL vs ESTIMADO; (II) resumen de cuentas; (III) M0 detallado y cinco siguientes resumidos, tap para detalle.
3. Cada punto/detalle incluye fuente, revision/epoch, moneda, certeza, corte temporal y tabla textual. Hueco no interpolado; acceso M+7/+12/+36 con rango, sin truncar storage. Gráfico expandido permanece dentro de Finanzas.
4. Cualquier retorno del teléfono/background pierde grants de lectura correspondientes y redacta datos. Reconstruir UI a partir de nueva consulta admitida, no de un valor cacheado. La vista deriva de Finance9/owner, no recrea balance en la presentación.
### P0-04 Finanzas MUTACIÓN (después de lector integrado)
1. Desde Chat o Finanzas permitir cuenta, ingreso/gasto, transferencia, compromiso/pago y presupuesto bajo autoría Finance, con contexto Workspace canónico. La revisión explicita owner, cuenta, moneda, fecha, valor e impacto, antes de confirmar.
2. Usar B7 W01/W06/W07 sin duplicar. `Approve` sólo una vez, fingerprint/epoch/version revalidados, recibo único, idempotencia por intención; no segundo gasto ni contabilidad de cuota vencida como pagada.
3. `UNKNOWN/RECOVERING_UNKNOWN`: consultar receipt original/reconciliar COMMITTED-only, jamás reenviar Apply. Rotación, vista atrás y cierre PID no deben inferir un COMMITTED por mensaje UI, ni perder un COMMITTED que tiene recibo.
4. Transacciones multiowner sólo por ruta W06/W07 autorizada y atómica; no habilitar pago bancario externo ni cambiar stock. Cancelar/desechar no modifica Reality.
### Fronteras de código candidatas, NO autorización de rutas
- Nuevos puertos/adapters del **nuevo host aislado** a Finance9 y proyección W08 bajo grants propios; preferir no tocar owners, Reality, kernel, contratos ni catálogos. No proponer aún nombre definitivo de variante/sourceSet.
- Referencias potenciales para delta mínimo: `FaroV5ShellNavigation.kt` (presentación y puertos), `FaroV5W01FinanceDevActivities.kt` (frontera nativa), `S4W01F2FinanceSessionActions.kt` (review/receipt), `FaroV5W08FinancePanel.kt` (leyenda y detalles); no tocar ni asignar READY sin grafo de imports, dependencias Gradle, root y UID.

## B5 — Adversariales de integración NUEVOS, no reejecutar motores B7 existentes
| ID | Escenario | Criterio binario / STOP |
|---|---|---|
| P0F-R01 | Gráfico con ARS+USD y saldo desconocido M-2 | Nunca sumar monedas; hueco, no cero; asOf y certeza legibles |
| P0F-R02 | Serie cruza 0 dos veces e incluye negativo proyectado | Eje cero permanente; rojo sólo segmentos/área bajo 0; punteado/etiqueta y texto accesible |
| P0F-R03 | Tap M+4 y abrir obligación M+36 desde nueva UI | Detalle cuotas/fechas/origen/certeza y retención futura, sin mutación ni rango truncado |
| P0F-R04 | Usuario quita grant Finance en split mientras gráfico se muestra | Datos redactados ANTES de reactivar; no recuperación por cache, nueva consulta explícita |
| P0F-W01 | Empezar gasto desde Chat activo y revisar desde Finanzas | Se vincula a mismo Workspace/owner y fingerprint; no chat inventado si el activo es válido |
| P0F-W02 | Doble tap de confirmación en nuevo host + rotación | Un único COMMITTED/receipt, recuperación por lectura; no segundo Apply |
| P0F-W03 | Apply incierto, ir a Inicio/volver/reiniciar nuevo sandbox | Conciliar recibo original, `UNKNOWN` conserva bloqueo hasta prueba, sin reenvío |
| P0F-W04 | Cambia cuenta/moneda/monto o pierde permiso entre Review y commit | Review stale bloquea nueva mutación; no gasto unilateral ni uso de huella vieja |
| P0F-W05 | Cancelar alta y editar límite de presupuesto | Descarte no escribe, presupuesto no mueve efectivo; recibo sólo tras acción nueva aprobada |
| P0F-W06 | Transferencia desde nueva UI con segundo efecto denegado | Adaptador no hace dos commits secuenciales; reutilizar W01/W06; una transacción o ninguna |
**STOP:** caso físico G15 previo con Apply/receipt INCONCLUSO — no repetir ni alterar sandbox. La prueba futura requiere package y UID nuevos, dos APK app+test de mismo firmante en una CI, manifiesto sin egress/backup, permisos por owner y una sola ejecución con pruebas dirigidas nuevas. W11-B sigue NO_READY_B6.

## B6/B7
B6 FUNCIONAL NOT_RUN. B7 funcional NOT_RUN. La presente preauditoría identifica riesgos y criterios, no certifica implementación ni crea permiso READY. No introducir APIs pagas/ISO/IRAM/Auto/Noche ni reprogramar Work.
