# Producto Primero · P0-04D2 · primer gasto sintético, de punta a punta

Unidad propuesta: `S4_PRODUCT_FIRST_F2_P004D2_EXACT_EXPENSE_DEV`. Baseline `a89caa0eadc6d6f402581a5e35c8850c9d4f4369`, guardia 48534244446 SUCCESS y writer RELEASED 3867. **NO READY.** B6/B7 NOT_RUN. No se cambia el permiso funcional.

## B1 — Evidencia y brecha
D1B B7 (CI 48532023532, 2 Android API35 + 3 JVM originales) demuestra alta ARS cero y recuperación del recibo en su propio Chat después de reiniciar, no un asiento. P0F-W01–W04 requieren un gasto desde el Chat activo, confirmación, idempotencia, recuperación y rechazo de aprobación obsoleta. `FinanceEntryRecordBinding` de W01 usa ENTRY_RECORD y payload tipado. Su revalidación por existencia de cuenta no basta aquí. `RealityStore.recordFinanceEntry` deriva moneda de la cuenta existente, inserta una fila y aumenta revisión; su admisión de SQL16 exacto no es un permiso para este caso. El digest de evidencia posterior al COMMIT de D1B abarca Reality: anexar un asiento a esa raíz haría que su testigo ya no identifique el mismo estado. No reutilizar ni modificar D1B/C2 ni las copias de lectura.

## B2 — Comparación y reutilización
Conservar el ciclo de intención/confirmación/recibo de V4.4 documentado en P0 Finanzas y la semántica positiva + EXPENSE de W01; no portar código ni cargar cuentas legacy. Adaptar de D1A/D1B el lease físico, pin, testigo material de un solo efecto, identidad durable y transición de Workspace seleccionado. Usar W06 sólo como antecedente de escritura y cierre transaccional, no como proveedor de grants. No hay segundo Workspace Android ni asientos derivados de texto libre.

## B3 — Alternativas contrastadas
[SQLite isolation](https://www.sqlite.org/isolation.html) describe conexiones aisladas y un writer; [Atomic Commit](https://www.sqlite.org/atomiccommit.html) sustenta mantener asiento/revisión/COMMITTED/recibo en una transacción Reality de un solo archivo. No usar ATTACH ni compensación entre commits. Usar del [ciclo de Activity Android](https://developer.android.com/reference/android/app/Activity#onTopResumedActivityChanged(boolean)) la distinción entre resumed y foco para no extender un gesto mientras hay más de una Activity reanudada. No tomar Android lifecycle como prueba de commit. Rechazar la habilitación general de Finance, el uso de la raíz certificada y el recibo simulado. Una futura raíz con múltiples mutaciones requiere un contrato propio de linaje autenticado; no se resuelve aquí debilitando el testigo.

## B4 — Contrato exacto y alcance propuesto (14 rutas)
Un caso único: **gasto ficticio DEV de ARS 12,34** (1234 minor units positivas, EXPENSE), cuenta ARS de prueba presembrada por exportador DEV autenticado, saldo de prueba suficiente, concepto/categoría/fechas/procedencia fijos. Perfil, raíz, puntero, operación, asset y alias/firma de testigo independientes de D1B/C2. Soportar recibo auténtico, no un pago ni movimiento externo. Sembrar desde paquete autenticado, con baseline conocido: no editar originales ni enrolar por escaneo; no resellar ni reemplazar material que ya exista. Exigir pin, identidad de archivo y generación/secuencia, revisión Finance inicial, cuenta y moneda exactas, y único nodo/contrato/command idénticos a revisión. Revalidar en alcance de escritura y al COMMIT. Abrir desde Finanzas DEV con el Chat canónico seleccionado, confirmación humana separada de Apply y contextos/revisiones no transferibles. Orden Workspace gate → owner lease → Reality; sin leer/escribir Workspace dentro de la sección de COMMIT. Dar permiso sólo a ENTRY_RECORD exacto y denegar otros mutadores. Vincular recovered receipt a identidad/fingerprint/tx/pin/digest y COMMITTED originales; nunca reenviar Apply por UNKNOWN. No incorporar este gasto a gráficos del perfil de lectura ni convertirlo en saldo real.

1. `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt`
2. `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/Sql16DevFinanceExpenseAdmission.kt`
3. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt`
4. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevProductFinanceExpenseHost.kt`
5. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevSyntheticEnrollment.kt`
6. `v5/maintenance/build.gradle.kts`
7. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt`
8. `v5/workspace/src/main/kotlin/ar/com/faro/v5/workspace/ConversationWorkspaceStore.kt`
9. `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevAuthority.kt`
10. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFinanceSyntheticRead.kt`
11. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFinanceReadView.kt`
12. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductExpenseReviewControls.kt`
13. `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4P004D2ExactExpenseAndroidTest.kt`
14. `.github/workflows/faro-v5-product-first-p004d2-exact-expense-android.yml`

## B5 — Criterios de salida y STOP
- JVM/SQLite real: rechazar falta de aprobación, otro plan, INCOME, cuenta/moneda/importe/concepto/revisión ajenos, grants incompatibles y sustitución de inode/pin/generación. Descartar no escribe. La revocación en el borde de COMMIT deja cero asiento, revisión y recibo nuevos. Aprobación válida deja exactamente una fila del fixture, revisión +1 y un COMMITTED/receipt en Reality, con importe/moneda correctos. Sin cambio de cuentas, apertura, transferencia, presupuesto, Outbox ni stores compañeros. Probar pérdida de ACK y lectura del recibo original; prueba incompleta mantiene UNKNOWN sin reaplicar.
- Android API35 ProductFirst DEV: origen sin autoridad inyectada por el test, offline/fuente 200%, mismo Chat y dos gestos explícitos; doble confirmación, cambio de Chat A→B→A/igual título, revocación y workspace ajeno sin reutilizar la aprobación. En fases con PIDs distintos y misma instalación, reabrir el Chat exacto y comprobar mismo recibo y un único asiento. Probar que revisar este perfil no cambia raíces y receipts de D1B/C2. Contrastar las regresiones diferenciales de cuenta/presupuesto que comparten lease/store, no las suites históricas completas.
- CI dirigida por SHA exacto, XML originales y verificación de integridad; sólo escribir tras guardia previa, aprobación humana de estas rutas, READY separado, preflight y writer exclusivo. STOP si se necesitan otros paths, grants genéricos, cambios de esquema, extracción de datos, o un mutable cross-profile. Ingreso, transferencia, aceptación G5 global, W11, Moto G15, main, V4.4, producción, pagos, stocks reales y Auto/Noche quedan fuera.
