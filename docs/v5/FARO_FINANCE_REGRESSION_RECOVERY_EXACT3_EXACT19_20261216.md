# FARO V5 — recuperar regresión sin rehacer M4B · dos paquetes exactos · NO READY
16/12/2026. HEAD 4ad47970a0bc710c362ebd1cd61182eba1656d04; guardia 49753303497 SUCCESS. M4B dirigido 22/22 y 8 PNG preservado. Fuente funcional 472bb81c756b0eb7b10530fa8c77da478f8d4f6d; 103 workflows 33 SUCCESS/48 SKIPPED/22 FAILURE. No se abre permiso ni se altera código. Objetivo humano: terminar Finanzas, Inicio congelado.
## B1
Unidad A: FARO_FINANCE_W01_REGRESSION_ORACLES_V1 (R3 por pruebas de autoridad, sin cambio productivo). Assertion real 49750825275 job 153261553584 línea 175: test exige que finance.transfer.record no obtenga grant. W01 C0 B7 20261118, SHA aef656804ed5f559f19181e9e50b00f407a89783, guard 44325816939, CI 44325818697 5/5, certificó transferencias atómicas ACTIVE9; FinanceOperations.ACTIVE_W01_ADDITIONAL_REVIEW contiene TRANSFER_RECORD. Emisor y test no cambian entre READY M4B y código M4B. Fallo actual no equivale a fallo de M4B ni a nuevo PASS global. El test no llega a sus verificaciones posteriores. F05 49750825535 build SUCCESS, XML reportado 9/0/0/0 frente a cuatro nombres históricos. D1B1C1 49750825602 build SUCCESS, XML reportado 8/0/0/0 frente a seis nombres históricos. Inspección de ambos fuentes de test y YAML confirma exactamente esos casos adicionales.
Unidad B: FARO_HISTORICAL_REGRESSION_GATE_ALIGNMENT_V1 (R3 CI). 19 workflows de B7 M4B quedaron rojos en preflight fijo por unidad/cantidad/rutas del padre. Inspeccionadas las 19 rutas a HEAD, todas con checkout fetch-depth 0 y persist-credentials false; cada bloque preflight aplica una unidad histórica literal. Precedente ya certificado: FARO_S4_W01_D1B1C1_REGRESSION_GATE_RED_FIX_20261117.md y B7 20261117, corrección de dos YAML por auditoría real del SHA, 40/40 regresión en cinco XML. No llamar verde a estas 19 suites no ejecutadas.
## B2
A: mantener las seis pruebas y sus nombres (oráculo B2D0 intacto). En deniesUnsupportedOperationsAndLostForeground usar una operación de lectura/no soportada y una operación desconocida para negar emisión; comprobar rechazo de transfer con opening no nulo y aceptación de transfer con opening nulo según contrato oficial, sin Apply; conservar todas las aserciones restantes de cuenta/entrada, revocación, receipt ausente, ledger vacío. No convertir un permiso emitido en autorización de Apply; no alterar emisor, owner, schema o contrato. Añadir a los dos verificadores la lista exacta de casos ya existentes sin cambiar las aserciones de XML cero fallos/errores/skip, sin cambiar pruebas ni triggers. F05 sumar w08SqlUnknownOpeningIsNotZeroAndVerifiedZeroIsReal, w08SqlPartialPaymentDoesNotDuplicateItsTemplateOrLedger, w08SqlLongRangeAndUnassignedAccountDoNotChangeAnyRows, w08SqlExpiredLiveAdmissionDoesNotDiscloseAccountsOrProjection, w08SqlConflictingMaterializedSlotsMakeForecastUnknown. D1B1C1 sumar failedTransientHealthCloseQuarantinesBeforeFallback, successfulTransientHealthAlwaysVerifiedClosesWithoutQuarantine.
B: reemplazar sólo cada bloque preflight específico histórico por `python3 scripts/quality/faro-protocol-gate.py --mode ci --head HEAD`, que verifica cadena, B1–B5, READY del padre de cada commit, rutas y B7 anterior; conservar triggers, nombres de jobs, compilación, casos, oráculos y artefactos, checkout completo. No quitar autorización ni añadir continue-on-error, ni saltar tests según SHA/unidad.
## B3
Separar A (3 rutas) de B (19 rutas) por límite máximo 20 y para no mezclar reparación de oráculos con control de CI. A primero, B sólo tras B7 y guardia de A, revalidar que los 19 blobs no cambiaron. No relanzar los 103 workflows M4B: A y B se disparan por sus propias rutas, conservar resultados M4B. Si surgen nuevos rojos, clasificar logs originales, STOP ante fallo funcional, no cambiar otros oráculos sin alcance. El gate general sigue intacto. El reemplazo de preflight histórico no sustituye el READY propio de ninguna nueva unidad.
## B4 — A exact3
- v5/store/reality/src/test/kotlin/ar/com/faro/v5/store/reality/RealityFinance9ActiveDevGrantPortTest.kt
- .github/workflows/faro-v5-s4-w01-d-commitment-lifecycle.yml
- .github/workflows/faro-v5-s4-w01-d1b1c1-finance9-cutover.yml
## B4 — B exact19
- .github/workflows/faro-v5-s4-w05-a2b1b0-atomic-apply.yml
- .github/workflows/faro-v5-s4-w04-b1a-household10-active-read.yml
- .github/workflows/faro-v5-w06-sql16-reviewed-apply.yml
- .github/workflows/faro-v5-s4-w05-a2b0c0-active-read.yml
- .github/workflows/faro-v5-s4-w05-a1c2g0-sql13-undo-write-admission.yml
- .github/workflows/faro-v5-s4-w05-a3a1c3b0-sql16-five-store-readback.yml
- .github/workflows/faro-v5-s4-w04-b0c3b1-household10-capture.yml
- .github/workflows/faro-v5-s4-w05-a2c0c1a-sql15-fivestore-semantic-readback.yml
- .github/workflows/faro-v5-s4-w05-a3a1c4j2s0b1c1-active-compatible-reader.yml
- .github/workflows/faro-v5-w06-sql16-atomic-core.yml
- .github/workflows/faro-v5-s4-w03-d1-reminder-core.yml
- .github/workflows/faro-v5-s4-w03-a-matter-persistence.yml
- .github/workflows/faro-v5-s4-w05-a2c1b-consume-atomic.yml
- .github/workflows/faro-v5-s4-w05-a2c1e-consumption-undo-atomic.yml
- .github/workflows/faro-v5-s4-w05-a1c2d-fbs2v10-five-store-replay.yml
- .github/workflows/faro-v5-s4-w05-a1c2e-sql13-active-dev-read.yml
- .github/workflows/faro-v5-s4-w05-a2b0b3-fivestore-replay.yml
- .github/workflows/faro-v5-s4-w05-a2c0c1b-sql15-active-wal-readonly.yml
- .github/workflows/faro-v5-s4-w05-a2e0-sql15-reservation.yml
## B5
A: CI B2D0 6/6, F05 9/9, D1B1C1 8/8; descargar originales, verificar nombres y hashes, guardia SUCCESS. Revisar que el resto del caso de revocación antes bloqueado sí se ejecuta. B: diff literal19 y cada YAML sólo paso de preflight, comparación automática de texto antes/después del bloque reemplazado, guardia propia y 19 suites con originales; no reducir cobertura. Si un workflow valida nombres históricos desfasados o falla un test, conservar evidencia y STOP. No modificar app, Inicio, producción, núcleo, permisos efectivos, datos, main, V4.4, G15, Auto/Noche. B6/B7 de ambos NOT_RUN, autorización humana por estos alcances y READY separados tras guardia. M4C (dinero libre, evolución diaria), M4D (atención y movimientos), refinamiento visual, M5 integral y M6 cierre siguen pendientes: preparar sólo después de resolver STOP, reutilizar diseño y código certificado; sin rediseñar ni inventar datos.
