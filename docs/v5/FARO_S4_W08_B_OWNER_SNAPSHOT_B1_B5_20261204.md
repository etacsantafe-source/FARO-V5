# W08-B · Datos autorizados de Finanzas · B1–B5 diferencial
Base 217c13d79a03bf449fa4e320fd631380e54bcc07; A y H3 B7 por separado, W01/W03 y W07 sin repetir. W08-C UI todavía pendiente.

## B1
W01 B3B2 confirma apertura Finance9 o deja desconocido; finance_opening_confirmation guarda fecha y monto, la API genérica sola no puede afirmar apertura histórica. finance_plan_item_payment enlaza egreso exacto con cuota, y finance_schedule retiene ventanas largas. Las cuotas Finance9 no declaran cuenta responsable hasta que exista un egreso; se pueden mostrar por moneda, pero no imputar una cuota no asignada a una cuenta. W03 Matters/MonthlyPlan no prueban un débito y no se añaden sus importes sin vínculo y consentimiento. W07 deposita hechos en una generación DEV separada; no sumar registros de dos roots ni presentar estimaciones Household como hechos. P07 M01–14 y P08 §10.
## B2
Reutilizar la misma sesión ACTIVE9 DEV de Finanzas W01 y su (admitted) foreground/loan/pointer, no overview() (puede conciliar Workspace) ni una conexión/sesión nueva. V4.4 antecedentes de calendario no acreditan pagos ni se modifican. El enlace a la sesión Android no se incluye en B; C utiliza el mismo préstamo Finance9 y lo valida en la app. No montar Finance16 productivo ni W07 en Finance9.
## B3
SQLite https://sqlite.org/lang_transaction.html y https://sqlite.org/wal.html: adquirir mutex/material gate y una sola transacción de lectura DEFERRED para ledger, apertura y cuotas. Validar antes/dentro/después y siempre ROLLBACK (lectura), no estado cacheado. Rechazar combinar llamadas dispersas o proyectar balance de Evidence/SIMULADO. Usar java.time civil, no expandir plantilla para materializar filas. Sin nueva librería.
## B4
Consultar bounded cuenta/ledger y origen confirmado; filtro efectivo/registrado al corte. Resolver pagos con IDs reales legibles y detectar información tardía, estados contradictorios y duplicaciones. Proyección por moneda o cuenta; en cuenta concreta marcar parcial si hay cuota sin atribución. Plantilla se expande sólo en memoria sobre meses vigentes, no inventar día exacto: en detalle marcar mes sin día confirmado. Materialización identificada por schedule+período evita sumar plantilla y egreso/compromiso; duplicados o una historia anterior del template que no pueda conocerse ponen parcial o bloquean futuro. Mostrar obligaciones explícitas M+7/+12/+36 aun sin poder afirmar saldo. No alterar API de mutación ni store, emisión, pagos, catálogo o Android en este paquete.
Rutas exactas:
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW08ProjectionSources.kt
- v5/owner/finance/src/main/kotlin/ar/com/faro/v5/owner/finance/api/W08BalanceProjection.kt
- v5/store/reality/src/test/kotlin/ar/com/faro/v5/store/reality/RealityFinance9CommitmentLifecycleTest.kt
- .github/workflows/faro-v5-w08-projection-source.yml
## B5
GO DEV READ_ONLY. Evidencia SQLite/CI: apertura confirmada/legado desconocido, cuota parcial vinculada al egreso y plantilla no duplicada, ventanas largas y conservación de filas/receipts, moneda y cuenta, revalidación revocada/no dato. Aritmética A en misma CI como delta por marca de fecha no exacta. Ninguna prueba implica producción ni W08-E.
