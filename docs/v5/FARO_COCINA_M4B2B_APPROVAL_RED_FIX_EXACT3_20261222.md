# FARO Cocina M4B2B — RED_FIX exact3 de aprobación PENDING — 22/12/2026
Base WAIT_CI eb71949fca3431c0f8cde6c37505d301983bb794, guardia 51033352542 SUCCESS, código f3a52602de682862312a15abfa203064f8ae58eb, guardia 51033306281 SUCCESS, writer RELEASED 4521. Misma unidad S4_PRODUCT_FIRST_COCINA_M4B2B_PREPARED_FOOD_DEV, subconjunto literal de las doce rutas autorizadas por el usuario ("Sí, autorizo exact12 y el encadenamiento completo"). No permiso nuevo fuera del alcance, sin modificar núcleo Workspace, Finanzas, Inicio, diseño aprobado ni otras unidades. NO READY hasta guardia documental.

## B7 — RED_FIX, no PASS
CI 51033307288 intento 1, job 157562613231, build positivo y JVM: FAILURE. Original ZIP 17537385646 descargado y SHA-256 comparado con GitHub: a17df45bd5cbd1ce8cbe3033e4f1832f4e426123981b1402124d125b65e0339c. XML maintenance 29, 24 PASS, 5 FAIL (todos productKitchenFood* nuevos), IllegalStateException Required value was null en checkNotNull(approve(pending)) líneas 5227/5306/5328. Generation/reality/surface y 31 Android NOT_RUN; negativas y read-only APK construidos, pero no instrumentados. No contar pruebas omitidas ni inferir funcionamiento. No rerun automático del mismo binario. Históricos anteriores abiertos; ningún cierre global.

## B1 — causa verificada
RecipeHost.approve intenta workspace.load(context) antes de aprobar. Contrato TrustedConversationApplyReviewPort.load y ConversationWorkspaceStore.load permiten sólo APPROVED/APPLYING/RECOVERING_UNKNOWN; PENDING retorna null por diseño. Las cinco fallas XML concuerdan exactamente. Defecto propio de transición, no infraestructura ni test. No violar frontera PENDING/Apply.

## B2
Conservar admisión tipada medida/uso/Undo, cantidad, unidad, revisión, preparación, lote, origin receipt, actor, chat, generación, epoch y fingerprint. Revalidar PENDING canónico antes de aprobar sin tocar la API de Workspace, no cambiar flujo humano, ni añadir rutas. Confirmación posterior mantiene load aprobado y canApply/receipt-only. En el test negar aprobación de borrador con autoridad/target distinto y aprobar sólo target exacto; preservar todas las aserciones originales.

## B3
Usar snapshotSelectedPlanReview con revisión actual y contexto exacto, que verifica sello/fingerprint en Workspace. Reconstruir plan canónico del actor food tipado con helper compartido con draft (mismo descriptor, payload, nodo, dependency stamps e idempotency key). Para Undo reconstruir desde COMMITTED exacto y origin verificado contra journal y receipt, no desde texto. Comparar fingerprint del plan reconstruido al del snapshot PENDING; decode con exactEpoch y canApply antes de workspace.decide. No ampliar load ni permitir ejecución PENDING. Mantener estados y deny si mismatch.
 
## B4 — exact3 literal
1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevRecipeSaveHost.kt`
2. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt`
3. `.github/workflows/faro-v5-product-first-cocina-m4b2-prepared-food-android.yml`
Workflow conservar alcance exact12 normal y añadir rama explícita marcada FARO-RED-FIX:M4B2B_APPROVAL_EXACT3 ligada a READY exact3, en tres jobs; mismo SHA, toda cobertura existente, oráculos nominales e imágenes. Recompilar pares para nuevo SHA, no reutilizar pares anteriores. Guardar originales incluso en fallo.
 
## B5
Preflight exact3 tras READY y diff estricto; auditar YAML/bash/Python y el contrato de transición. 160 JVM +31 Android previstos, misma cobertura que exact12, nuevas aserciones de fingerprint/grant incorrecto dentro del caso de negativas; nunca reducir oráculos. Verificar todos originales nominales, APK/fixture/device hashes y PNG a 100/200 antes de B7. No afirmar compilación/funcional local sin SDK. STOP ante rojo o evidencia ausente. Sin producción/G15.
