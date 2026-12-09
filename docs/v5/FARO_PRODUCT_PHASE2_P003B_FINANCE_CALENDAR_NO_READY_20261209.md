# P0-03B · Finanzas de solo lectura: ventanas extendidas · preauditoría diferencial

Unidad candidata `S4_PRODUCT_FIRST_F2_P003B_FINANCE_CALENDAR_WINDOWS_DEV`. Base funcional `f9e844c4b1291dbf7073e7c9d5cecd21af719f2d`; pendiente aprobación exacta, guardia documental y READY propio. **Sin código ni pruebas nuevas.**

## B1
El B7 P0-03A demuestra vista anual y detalles M0…M+5. `W08BalanceProjection.project` deja gráfico actual y desplaza sólo detalles (0…114 en el motor). En cambio `FileSql16DevRootLeaseOwner.observePinnedFinanceRadarDevOnly` y `RealityStore.snapshotPinnedSql16FinanceProjectionDevOnly` rechazan offset distinto de 0 por contrato; no aflojar ese límite W09. `finance_plan_item` no tiene account_id. W08 conserva `account=null` y no lo imputa a cuentas; puede retornar estimación parcial/hueco y referencias no atribuibles, nunca mostrarlo como saldo/compromiso de la cuenta elegida.

## B2
Reutilizar W08 motor, garantías W09 E3A y ProductFirst A. V4.4 sólo auditoría histórica UX; no copiar datos ni motores. No usar W01 overview/receipts (pueden reconciliar). No duplicar ledger ni tocar origen validado o usar grants cruzados.

## B3
[Android UI state production](https://developer.android.com/topic/architecture/ui-layer/state-production): separar resultado efímero de eventos, no persistir detalle de cuentas en la vista. [SQLite query_only](https://www.sqlite.org/pragma.html#pragma_query_only): reforzar lectura sin sustituir la apertura read-only ni el lease. Alternativas rechazadas: reetiquetar M+0 como M+36, repetir efectivo fuera de cobertura, extender acceso genérico anterior o sumar compromisos de moneda/cuenta no atribuida.

## B4
Propuesta: nueva consulta Finance read-only para ventanas prefijadas M0, M+7, M+12, M+36, sólo la misma imagen sintética A y cuenta explícita (ARS o USD). Distinta entrada de owner con operación, raíz, full pointer, sello/pin, identidad de host, cuenta/moneda y **offset del ticket** vinculados exactamente; fuera de lista o ticket ajeno se deniega. Reusar factoring privado de custodia y lectura, conservar sin cambios semánticos la entrada histórica offset0 y su chequeo. No extender offset en W09, introducir grant público general ni aceptar apoyo de otro owner. Cada toque de ventana crea consulta/corte efímeros; no mantener vista antigua ante revocación o tras cambio de cuenta. El gráfico anual conserva meses centrales; la lista de detalle indica su ventana, el corte, el saldo base y la certeza. Para compromisos sin cuenta no mostrar importes/IDs en detalle de cuenta; una proyección no atribuible se marca parcial/no disponible, no 0 ni "sin compromisos". Un calendario general de compromisos y P0-04 quedan en otro scope. Conservar A y su raíz/testigo; fixture adversarial de obligaciones para tests backend antes de sellar, no da autoridad ni se instala con el APK cotidiano.
Rutas literales propuestas, exactamente nueve:
1. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFinanceReadView.kt`
2. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFinanceSyntheticRead.kt`
3. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevSyntheticEnrollment.kt`
4. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt`
5. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevPinnedHouseholdSession.kt`
6. `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt`
7. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt`
8. `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4P003BFinanceCalendarAndroidTest.kt`
9. `.github/workflows/faro-v5-product-first-p003b-finance-calendar-android.yml`

## B5
Pruebas nuevas y diferenciales: solicitud M36 con ticket M7/0, otro offset/moneda/puntero/raíz, cargo sin cuenta y revocación en vuelo deben negar o dejar hueco; sin números ni IDs de otro contexto. Afirmar períodos M+7/12/36 por resultado auténtico, gráfico central sin desplazamiento falso, cambios de foco y de cuenta, API35 al 200 %, bytes y permisos preservados. Verificar que el camino W09 histórico todavía niega offsets extendidos; no repetir 16 tests W08 certificados. Exigir XML originales, SHA exacto, sin mutar datos reales, W11, G15 o producción. No READY con este documento.
