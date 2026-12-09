# Producto Primero · P0-04B · revisión visible de presupuesto de prueba

Base `0c91898c4ac3ad29c6e9831c29fd031de543bb56`. Guardia 48400474402 SUCCESS. Unidad propuesta `S4_PRODUCT_FIRST_F2_P004B_PRODUCT_BUDGET_PREVIEW_REVIEW_DEV`. B1–B5 diferencial, DOC_ONLY, permiso BLOCKED, B6/B7 NOT_RUN. No altera el cierre P0-04A.

## B1
P0-04A probó guardas transaccionales del Chat seleccionado, no UI (4 XML JVM, 48399973659). FaroV5ProductFirstDevActivity ya monta el panel nativo de Finanzas sólo en ProductFirst; en ese panel no hay Review ni port Review de Chat. FaroV5V2CoreDevAuthority.Session posee el Workspace canónico y verifica puntero/lease. ConversationWorkspaceStore ya incluye transacción con ProductChatCommitFence para Chat, pero sus métodos nuevos de Review no conectan todavía ese testigo al COMMIT. CanonicalPreparedPlanEnvelopeVerifier valida el envelope y fingerprint, no otorga capacidad para ejecutarlo.

## B2
Reutilizar Workspace, plan canónico, actividad y montaje nativo del lector de Finanzas. W10P1 aporta evidencia del presupuesto real DEV y recuperación, pero su propio root/Chat no sirven como autoridad de ProductFirst. V4.4 es referencia de visibilidad humana, no del gate nuevo; no migrar datos ni código. El port compartido de Chat carga revisiones automáticamente y tiene decisiones separadas de la lectura; no conectarlo sin una vinculación del gesto al contexto que el usuario vio. No ampliar SurfaceHost ni otros módulos para este alcance.

## B3
ADAPTAR [eventos de UI Android](https://developer.android.com/topic/architecture/ui-layer/events): crear por gesto explícito, leer estados del owner y no volver a ejecutar el gesto al recrear. ADAPTAR [top resumed](https://developer.android.com/reference/android/app/Activity#onTopResumedActivityChanged(boolean)): lifecycle solo no equivale a foco; combinar ventana, Activity superior y destino. RECHAZAR Review falsa sólo en memoria (no prueba persistencia); RECHAZAR portar Apply de W10 o usar el lease de la copia P0-03B como autoridad. Sin dependencias nuevas.

## B4
Una sola Review de ejercicio por Chat DEV, iniciada desde Finanzas y vinculada al Chat activo existente, identificado en el panel. Si no hay Chat válido, pedir seleccionar uno, nunca crearlo. Materializar únicamente una Review real de Workspace con envelope canónico de demostración **READ_ONLY e INTERNAL_ONLY**, identificador propio no registrado ni enlazado a un ejecutor y etiqueta visible «Revisión de prueba. No aplica cambios». Nunca promover ese envelope a BUDGET_SET. El presupuesto mostrado es fijo y ficticio, no lee ni escribe Reality/Finance ni usa el grant de la proyección. Sólo opciones Confirmar revisión y Descartar, sin botón Apply, texto de recibo o llamada financiera.
- Session ofrece un adaptador estrecho sólo en el launcher ProductFirst validado; no devuelve store ni token a la interfaz. Antes y después valida puntero, lease y autoridad del mismo Workspace. La lectura se limita al identificador de Review de prueba derivado del Chat, no una búsqueda de «última Review».
- Contexto de confirmación efímero: chat, revisión de Workspace, revisión/fingerprint de Review, sesión de pantalla y destino. Utilizar el ProductChatCommitFence existente como base de un gate obligatorio adicional para los dos endpoints selected, dentro de la transacción y antes de COMMIT, manteniendo valores por defecto legacy. Revocar bajo el mismo orden de exclusión ante pérdida de foco o salida. No abrir otro Workspace ni otro root.
- No crear ni confirmar al volver del fondo/rotar. Para reabrir, gesto explícito y lectura del ID exacto en el Chat seleccionado, contexto fresco; una decisión vieja ya no vale. No recrear tras descarte ni duplicar si hay resultado incierto. No habilitar Apply ni siquiera para un estado APPROVED. P0-04C tendrá su propio diseño de admisión Finance, copia SQL16 de escritura, revisiones ejecutables y verificación por recibo original.

Ocho rutas literales propuestas:
1. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFirstDevActivity.kt`
2. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFinanceReadView.kt`
3. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductBudgetReviewControls.kt`
4. `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevAuthority.kt`
5. `v5/workspace/src/main/kotlin/ar/com/faro/v5/workspace/ConversationWorkspaceStore.kt`
6. `v5/workspace/src/test/kotlin/ar/com/faro/v5/workspace/WorkspacePlanReviewT2Test.kt`
7. `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4P004BBudgetPreviewReviewAndroidTest.kt`
8. `.github/workflows/faro-v5-product-first-p004b-budget-preview-review-android.yml`

## B5
JVM SQLite: revocar dentro del fence con la operación lista pero antes de COMMIT, rollback de creación y decisión sin filas nuevas, claves consumidas ni revisión cambiada; conservar los caminos sin fence certificados. Android API35 200%: iniciar desde Finanzas con Chat seleccionado, una Review persistida por gesto/doble gesto, confirmar/descartar según estado, pérdida de foco, cambio/retorno A→B→A, retorno/rotación sin reejecutar; reapertura explícita por el ID exacto; sin recibo/Apply/export, sin INTERNET y bytes de Reality/raíces de lectura intactos. XML originales del SHA exacto y guardia requerida. No se ejecutan pruebas físicas, W11, producción ni movimientos de dinero.
