# W09-E3A · Port de una cuenta Finance DEV sobre SQL16 activo (preauditoría funcional)
Unidad candidata S4_W09_E3A_SQL16_FINANCE_OWNER_READ_DEV. Sólo lectura interna de maintenance/reality antes de superficie Android. No es READY ni B7 global. Revalidar contra el SHA certificado de E1B.

## B1 — Evidencia
W06 prueba que las filas de Finance y Household coexisten, no un grant de lectura de Radar. W08 Active9 exige user_version 9; el perfil WAL activo SQL16 de Reality excluye financeActive9. El port sellado Finance9 Stage16 no acepta WAL/SHM y no se usará para activo. P1/P2 y W05 recortan la ruta correcta: FileSql16DevRootLeaseOwner.withPinnedHouseholdSessionDevOnly, withPinnedHouseholdCustody y el scope de sesión existente retienen el mismo lease/root/identidad/close reverso. Conservar esos controles, no abrir grafo aparte.

## B2 — Reutilización
Mismo W08BalanceProjection y RealityW08ProjectionSources: selección por cuenta y moneda obligatoria, mismos estados REAL y ESTIMATED, misma aritmética. No exportar listas ni transacciones al consumidor, no reutilizar el administrador de Finance de W06. Reutilizar RecipeRig/fixtures SQL16 test, y las regresiones P2/W06 sólo si el delta afecta sus garantías, no repetir matriz.

## B3 — Alternativas primarias
SQLite Write-Ahead Logging https://sqlite.org/wal.html y transacciones https://sqlite.org/lang_transaction.html: leer desde una transacción WAL-aware en la conexión activa exacta; no immutable=1 en activo, no copia a staging para simular el saldo actual ni checkpoint forzado. AOSP Android Application Sandbox https://source.android.com/docs/security/app-sandbox: sin cruzar apps. Descartar cambiar allowlist y usar w08Read(schema=9) para pasar 16 a ciegas. El trabajo es interno al owner; un launcher futuro requiere su propio permiso y mandato, no se monta en esta unidad.

## B4 — Forma, scope y aceptación
Candidato exact5:
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevPinnedHouseholdSession.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- .github/workflows/faro-v5-w09-e3a-active16-finance-read.yml

Agregar operación de lectura exacta a la conexión SQL16 read-only de la sesión ya retenida. No cambiar los perfiles ni w08ProjectionInActiveFinance9Dev(). Bloquear sesión de Apply/Recipe/W06, contexto de otro gate, sin cuenta exacta, otro principal o permiso desactualizado. El elemento de admisión Finance es distinto del de Cocina y no puede derivarse de éste; como puente interno de prueba mantener su factory cerrada dentro de maintenance/owner, no objeto DAO público, no exponerse todavía a UI. Amarrar principal, generación, epoch, cuenta, moneda, pin y sello de la sesión; revalidar antes, después y al devolver el DTO, no aceptar snapshot cuando se revoca el owner, no sumar monedas. Devolver sólo datos tipados proyectados, sin conexión ni gastos nuevos. Confirmar no cambios a filas/recibos ni al puntero, y originales intactos. Fixtures SQL16 reales con cuenta de otra moneda, cierre confirmado vs proyectado, dato exclusivo de WAL, denegación exacta, revocación antes/durante, lease ajeno, ABA por cambio de secuencia, que no se escapa fuera de la sesión y que sigue disponible el plan de Cocina misma generación. Correr sólo nuevos casos por SHA; XML originales.

## B5 — Puerta
Sin evidencia de un port ACTIVE16 autenticado, no habilitar la variante integrada ni cambiar la Activity. Las rutas son candidatas hasta fijar la identidad interna del owner a partir de las funciones reales; exigir READY separado y guardia. GO únicamente para dicha arquitectura si se satisfacen los límites sin crear grant público ni írse al writer (de negocio); cualquier excepción mantenida por W05 queda intacta. No W09 global ni W10/W11. Restricciones productivas, pagos, stock, Moto G15 y egress no cambian.
