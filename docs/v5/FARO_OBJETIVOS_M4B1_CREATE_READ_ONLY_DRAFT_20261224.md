# Objetivos M4B1 — preparación READ_ONLY, NO READY
Base 3fff649cc5575ac541b843da9ed5a1b07ab57650 (M4A B7 pendiente). Resultado siguiente propuesto: alta de un objetivo sintético en ProductFirst DEV, título/detalle, prioridad canónica, fecha y meta opcionales con unidad/currency explícita; estado PLANNED según binding N030, Review→Approve→Apply→COMMITTED→recibo original, recuperación sin reenviar. No CRUD general; M4B2 evolución/edición/progreso/plan/Undo según contrato, M4C Chat contextual independiente, M5/M6.
Hallazgos: Sql16DevObjectiveCreateGrant y Admission W10 restringen w10-objective-fixed-dev sin target ni due; withPinnedObjectiveCreateFixture exige raíz/operación/generación W10 y abre Workspace del bundle. No se pueden reutilizar como permiso ProductFirst ni abrir W10, ni mutar P002B READ_ONLY sellado. Reutilizar N030 ObjectiveReviewOperations.CREATE/ObjectiveReviewedEdit/ObjectiveEditIntent/ObjectiveReviewedEditBinding y promoción exacta existente en RealityStore. La variante nueva de admisión necesita witness físico/raíz/seq/gate, intent canónico único con equivalencia de efecto, snapshot vacío esperado y digest post exacto, fence ProductChatCommitFence antes del COMMIT; mantener constructor y comportamiento W10 sin expansión. Precedente Asuntos M4B1 exact16, namespace de Workspace y withExactProductMatterCreateWorkspace no heredables, agregar seam Objective de forma limitada. Root nuevo propuesto faro-p2-sql16-productfirst-objective-write-v1, operación objetivos-m4b1-original, generación objetivos-m4b1-sql16, seq32 y target objetivos-m4b1-created-dev, de aprobación humana posterior. Exporter sintético independiente, cinco stores, HMAC keystore, evidencia durable antes de commit, no falsa reconciliación. Conectar Workspace ProductFirst seleccionado actual, no bundle Workspace; cambiar chat/foco/epoch/destrucción/TTL revoca. Recovery puede consultar y reconocer recibo exacto pero no reaplicar. Separar datos de P002B y resultado de la nueva raíz, sin presentar catálogo global.
Rutas candidatas (16, revisión final contra HEAD tras M4A B7):
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/Sql16DevObjectiveCreateAdmission.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevSyntheticEnrollment.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevProductObjectiveCreateHost.kt
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- v5/maintenance/build.gradle.kts
- v5/workspace/src/main/kotlin/ar/com/faro/v5/workspace/ConversationWorkspaceStore.kt
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevAuthority.kt
- v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductObjectiveWriteEnrollment.kt
- v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductObjectiveCreateController.kt
- v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFirstDevActivity.kt
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ObjectiveProductSurface.kt
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5SurfaceHost.kt
- v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4ObjectiveM4B1CreateAndroidTest.kt
- .github/workflows/faro-v5-product-first-objectives-m4b1-create-android.yml
B5 plan: adversarial revocation late before COMMIT, exact target/form/currency/due/metric, wrong chat/root/pin/sequence/ABA, single transaction+receipt, interrupted acknowledgement, restart and no duplicates, before/after hash four companion stores+P002B intact, W10 legacy constraints preserved, no broader owner authority. Android 100/200 directed + impacted M4A read/Radar. No code, approval, READY ni pruebas nuevas de B1. Revalidar rutas, necesidad de parser y target y la compatibilidad de writer/receipt ante HEAD final; si más rutas, STOP. No main/V4.4, G15/W11/producción/pagos/stock, Auto/Noche, datos reales ni servicios pagos.
