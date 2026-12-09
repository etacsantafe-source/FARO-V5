# Producto Primero · P0-04A · revisión vinculada al Chat activo

Base exacta `d8eafb81575a8cc0caff83a0d280739d64982402`, guardia 48392890570 SUCCESS. Unidad `S4_PRODUCT_FIRST_F2_P004A_SELECTED_WORKSPACE_REVIEW_DEV`. B1–B5 diferencial, NO READY. Sin código, CI funcional o pruebas nuevas. El permiso anterior sigue BLOCKED.

## B1
P0-03B B7 (CI 48389315465, 4 XML verificadas): sólo lectura. W10P1 B7 (CI 47566634090): presupuesto sintético, recibo y recuperación verificados en root W10. FaroV5ProductFirstDevActivity abre su propio Workspace WORKSPACE_ONLY. FileSql16DevRootLeaseOwner exige explícitamente root/operación/generación de W10 para su host de presupuesto; Sql16DevFinanceBudgetHost.selected() valida grant.chat contra el Workspace de ese root. No prueba que la Review pertenezca al Chat que Producto muestra.

## B2
Reusar ConversationWorkspaceStore y CanonicalPreparedPlanEnvelopeVerifier. createPlanReview valida token, revisión y chat no archivado, pero no compara activeConversationId; el replay se resuelve antes de verificar revisión. transitionPlanReview valida identidad de Review, no la selección y revisión de Workspace. Son contratos legítimos del legado: no cambiarlos. La UX V4.4 no provee esta garantía de selección en una transacción de Workspace V5.

## B3
ADAPTAR [Android data layer](https://developer.android.com/topic/architecture/data-layer): una única fuente canónica, no la UI ni un Chat espejo. RECHAZAR [SQLite ATTACH](https://www.sqlite.org/lang_attach.html) como supuesta atomicidad entre dos bases WAL tras un corte. RECHAZAR copiar el root o el host W10. REUSAR más adelante su patrón de intento/recibo COMMITTED, sin tratar la aprobación como permiso de escritura. Sin dependencias ni servicios nuevos.

## B4
Agregar entradas staged separadas para crear y aprobar/descartar una Review del Chat seleccionado. Comparar token nativo, conversación activa y revisión exacta de Workspace dentro de la transacción existente, ANTES de un replay o de una escritura. No crear filas o claves de idempotencia ante rechazo. Ante respuesta incierta, releer esa Review por ID exacto; no volver a ejecutar Apply. Mantener intactos los caminos legacy, schema, Activity, catálogo y Reality. Esta unidad no expone UI ni inicia presupuestos: solamente establece la guarda reutilizable que impide asociar una Review a otro Chat.

Tres rutas literales propuestas:
1. `v5/workspace/src/main/kotlin/ar/com/faro/v5/workspace/ConversationWorkspaceStore.kt`
2. `v5/workspace/src/test/kotlin/ar/com/faro/v5/workspace/WorkspacePlanReviewT2Test.kt`
3. `.github/workflows/faro-v5-product-first-p004a-selected-review-jvm.yml`

## B5
Casos en SQLite real JVM: (1) selección y token correctos admiten una sola Review PENDING; otro Chat y token ajeno no dejan filas; (2) cambio A→B→A niega revisión de Workspace antigua antes de crear/decidir; (3) cambio/archivo de Chat y fingerprint ajeno impiden aprobar/descartar; positivo con contexto fresco y comprobación tras reapertura; (4) doble solicitud/replay obsoleto no duplica ni actualiza de más; conservar regresión staged legacy. CI dirigida por SHA y XML originales. Android y Moto G15 no forman parte del alcance.

Siguiente paquete, todavía READ_ONLY: usar el Workspace real para mostrar la Review de un presupuesto sintético no monetario, con concesión independiente de Finance y una raíz SQL16 que no sea la de lectura ni W10. Demostrar autorización final, rechazo por contexto ajeno y recuperación del mismo recibo COMMITTED sin despachar otra vez. No habilitar pagos, ledger, stock, W11 o producción.
