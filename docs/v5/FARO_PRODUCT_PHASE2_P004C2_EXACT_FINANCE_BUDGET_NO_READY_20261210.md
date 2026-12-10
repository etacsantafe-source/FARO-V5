# Producto Primero · P0-04C2 · aplicar un presupuesto sintético y recuperar su recibo

Base exacta `c618f4d08ea0418b21978375b673741b4f3ce2e6`; guardia 48422221236 SUCCESS; writer observado RELEASED 3811. Unidad propuesta `S4_PRODUCT_FIRST_F2_P004C2_EXACT_FINANCE_BUDGET_DEV`. B1–B5 diferencial, **NO READY**, autorización puntual pendiente. B6/B7 NOT_RUN. El permiso C1 permanece consumido y BLOCKED.

## B1
C1 certificó aprovisionamiento autenticado e inmutable hasta el primer Apply (48420520678, 3 XML), no autorización de negocio. C2 debe abrir legítimamente la segunda copia también tras su primera mutación. B (48410050115) ya resuelve selección y revisión Workspace, pero su envelope no ejecutable no se promueve. W10P1 (47566634090) prueba el presupuesto no monetario y recibo genuino en una sola Reality, pero su host abre otro Workspace bajo una identidad W10 fija. ProductFirst debe usar el Chat que se ve, sin clonar conversaciones ni reconocer en el Workspace técnico de la copia. Aceptación: una acción humana explícita, review de plan ejecutable nuevo, confirmación, Apply explícito y un recibo exacto accesible tras reinicio.

## B2
La matriz V4.4→V5 P03 (R04/R17) conserva invariantes de Apply, no permisos, código ni datos legacy. Reusar C1 (asset/firma HMAC de instalación, pin y custodia), P0-04A/B (CAS de selección, revision/token y fence de gesto), y de W10 únicamente contrato canónico N-029 Finance BUDGET_SET, binding y semántica de recibo exactos. El único cambio material autorizado sería el límite ficticio ARS 123,45, enero 2100, clave reservada del contrato existente; no saldo, gasto, pago, transferencia ni movimiento de stock.

## B3
ADAPTAR [SQLite WAL](https://sqlite.org/wal.html): no hay commit atómico entre distintas bases adjuntas bajo WAL. Usar una transacción material de Reality para límite + intento COMMITTED + recibo; Workspace registra inicio y reconoce el resultado después, no simular una transacción entre ambas. ADAPTAR [lifecycle de Android](https://developer.android.com/reference/android/app/Activity#onTopResumedActivityChanged(boolean)) a la barrera ProductFirst de sesión/ventana: lifecycle es señal de revocación, no grant. DESCARTAR copiar Chat, habilitar el host W10 para raíces arbitrarias, promover el preview o volver a instalar la imagen para abrir una base cambiada.

## B4
Un paquete integrado porque autenticación post-Apply, ejecución real y presentación del recibo deben probar el mismo recorrido. Perfil WRITE_SEED fijo: manifiesto, HMAC, UID/paquete, root, pin, operación y generación/secuencia; conservar la verificación estricta de C1 sin modificar su semántica. Antes de la primera ejecución exigir estado prístino. Para reapertura, evaluar identidad persistente de instalación y archivo, más sello/estado esperado de los otros cuatro stores, y admitir Reality sólo si satisface el estado permitido de la operación exacta. No confiar en un hash reseñado desde disco, en un prefijo de Review, en el último recibo ni en integridad SQL por sí sola. Registrar testigo de intención autenticado, separado del de instalación, con identidad de archivo, contexto canónico, fingerprint y transacción. Nunca regenerarlo desde lo hallado. Sin testigo/recibo suficiente: UNKNOWN o denegado, sin reparación automática ni reenvío de Apply.
   
Grant Finance de un solo propósito, propio del gesto/sesión, operación y raíces. La capacidad para observar/reconocer no habilita escrituras de Finance. El adaptador host, no la UI, valida token/revisión/selección y estado REVIEW/APPROVED/APPLYING/COMMITTED. Permitir recuperación de la misma Review bajo sesión nueva sólo con reautorización y prueba exacta; no requiere reactivar el grant anterior. No exponer store, lock, credencial o pin en UI.
   
Orden: tomar el cierre del perfil de instalación y su custodia únicamente en la vía de Finance; no esperar el lock Finance desde una transacción Workspace ni desde el monitor de UI. Separar los mutex SQLite y serializar selección/revisión frente a la sección final de commit mediante un fence de sesión acotado; no hacer I/O de Workspace o esperar otros locks desde el COMMIT de Reality. Revalidar allí el testigo de selección vigente y la autorización Finance; reusar el alcance de transacción de AtomicApply, no un callback que sólo compruebe antes y permita una brecha hasta COMMIT. Si la barrera no puede demostrarse sin inversión de locks, cambiar el diseño y volver a auditar, no ampliar esas rutas implícitamente.
   
Rutas literales propuestas (14):
1. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFinanceSyntheticRead.kt`
2. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFinanceWriteEnrollment.kt`
3. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFirstDevActivity.kt`
4. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductBudgetReviewControls.kt`
5. `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevAuthority.kt`
6. `v5/workspace/src/main/kotlin/ar/com/faro/v5/workspace/ConversationWorkspaceStore.kt`
7. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt`
8. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevSyntheticEnrollment.kt`
9. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevProductFinanceBudgetHost.kt`
10. `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/Sql16DevFinanceBudgetAdmission.kt`
11. `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt`
12. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt`
13. `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4P004C2ExactBudgetAndroidTest.kt`
14. `.github/workflows/faro-v5-product-first-p004c2-exact-budget-android.yml`

## B5
Aceptar únicamente con pruebas dirigidas (XML originales por SHA): (1) negación antes de aprobar, con lector, otra raíz/generación/plan o selección A→B→A; (2) pérdida de foco/revocación en límite de commit, rollback sin recibo; (3) doble pulsación, ante concurrencia y reinicio, exactamente un cambio de límite y un intento COMMITTED/recibo; (4) corte tras commit antes del reconocimiento, observar y reconocer sólo ese tx, sin segundo Apply; estado incompleto queda UNKNOWN; (5) reemplazo o testigo ajeno, denegar sin recrear ni borrar; (6) mismo manifiesto Android API35, launcher ProductFirst DEV, sin INTERNET; root de lectura y las filas ajenas de Finance y otros owners intactas. Verificar exactamente recibo/tx/fingerprint, no sólo contador o texto. Mantener W10/W11, Moto G15, V4.4, main, producción, APIs pagas y Auto/Noche fuera. Ninguna prueba ejecutada en esta preauditoría.
