# W09-E3A · Port de una cuenta Finance DEV sobre SQL16 activo (contrato diferencial)
Unidad S4_W09_E3A_SQL16_FINANCE_OWNER_READ_DEV. Base E1B checkpoint 5e85ef3c4ca8e37eee290b56d20d49cbb623e27f. Sólo lectura interna de maintenance/reality antes de superficie Android. Esta preauditoría no es READY ni B7 global.

## B1 — Evidencia
W06 prueba que las filas de Finance y Household coexisten, no un grant de lectura de Radar. W08 Active9 exige user_version 9; el perfil WAL activo SQL16 de Reality excluye financeActive9. El port sellado Finance9 Stage16 no acepta WAL/SHM y no se usará para activo. P1/P2 y W05 recortan la ruta correcta: FileSql16DevRootLeaseOwner.withPinnedHouseholdSessionDevOnly, withPinnedHouseholdCustody y el scope de sesión existente retienen el mismo lease/root/identidad/close reverso. Conservar esos controles, no abrir grafo aparte.

## B2 — Reutilización
Mismo W08BalanceProjection y RealityW08ProjectionSources: selección por cuenta y moneda obligatoria, mismos estados REAL y ESTIMATED, misma aritmética. No exportar listas ni transacciones al consumidor, no reutilizar el administrador de Finance de W06. Reutilizar RecipeRig/fixtures SQL16 test, y las regresiones P2/W06 sólo si el delta afecta sus garantías, no repetir matriz.

## B3 — Alternativas primarias
SQLite Write-Ahead Logging https://sqlite.org/wal.html y transacciones https://sqlite.org/lang_transaction.html: leer desde una transacción WAL-aware en la conexión activa exacta; no immutable=1 en activo, no copia a staging para simular el saldo actual ni checkpoint forzado. AOSP Android Application Sandbox https://source.android.com/docs/security/app-sandbox: sin cruzar apps. Descartar cambiar allowlist y usar w08Read(schema=9) para pasar 16 a ciegas. El trabajo es interno al owner; un launcher futuro requiere su propio permiso y mandato, no se monta en esta unidad.

## B4 — Forma, scope y aceptación
Paquete exact5:
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevPinnedHouseholdSession.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- .github/workflows/faro-v5-w09-e3a-active16-finance-read.yml

Agregar operación de lectura exacta a la conexión SQL16 read-only de la sesión ya retenida. No cambiar los perfiles ni w08ProjectionInActiveFinance9Dev(). Bloquear sesión de Apply/Recipe/W06, contexto de otro gate, sin cuenta exacta, otro principal o permiso desactualizado. Ticket interno de Finance en el módulo maintenance: principal y epoch de owner obligatorios, referencia viva revocable, cuenta/moneda, pin/sello y puntero completo, inicio y vencimiento. El host read-only acepta sólo igualdad de referencia del ticket de Finance y nunca deriva el ticket del Kitchen grant. No se introduce issuer Android ni se confiere autoridad a un nuevo actor de app. La prueba dirige ese contrato con un emisor interno de fixture, no afirma identidad humana ni ACL Android real. Amarrar principal, generación, epoch, cuenta, moneda, pin y sello de la sesión; revalidar antes, después y al devolver el DTO, no aceptar snapshot cuando se revoca el owner, no sumar monedas. Devolver sólo datos tipados proyectados, sin conexión ni gastos nuevos. Confirmar no cambios a filas/recibos ni al puntero, y originales intactos. Fixture SQL16 de W06 real en una copia DEV: un gasto de 125 queda sólo en WAL después de crash; el main immutable previo no tiene la fila, el lector Finance sí desciende de 500 a 375 en el corte y mantiene cierre estimado/moneda ARS. Afirmar no cambios a originales, receipts ni stock e igualdad del full pointer. Prueba negativa independiente: ticket revocado, mismo valor con otra referencia, selección/currency distinta, expiración, reloj fuera de ventana y nueva secuencia con misma generación se rechazan; revalidar al terminar bajo la custodia existente. Correr sólo nuevos casos por SHA; XML originales.

## B5 — Puerta
Sin evidencia de un port ACTIVE16 autenticado, no habilitar la variante integrada ni cambiar la Activity. GO para el port interno y prueba real después de guardia, READY exact5 y preflight; sin crear grant público ni habilitar el writer de negocio. Cualquier excepción mantenida por W05 queda intacta. B7 sólo podrá certificar el port con custodia y ticket interno de fixture; montaje Android integrado requiere paquete separado. No W09 global ni W10/W11. Restricciones productivas, pagos, stock, Moto G15 y egress no cambian.
