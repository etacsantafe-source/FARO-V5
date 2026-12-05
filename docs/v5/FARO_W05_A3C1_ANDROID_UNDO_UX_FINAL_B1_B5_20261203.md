# A3C1 · Undo visible de preparación y accesibilidad del cierre Android

Unidad S4_W05_A3C1_ANDROID_PREPARATION_UNDO_ACCESSIBILITY_DEV; base 028a3d4c962d4a3bd235e3bf7fe2014a7badcd42; todavía sin READY.

## B1 — Evidencia
Lectura y operador recetas/menús B7, preparación multi-lote B7 en Android al 200 %, Undo nativo autenticado A3B1 B7. El contrato A3C1 requiere recibos y Undo visibles/operables. Falta gesto separado ligado al recibo exacto e inspección del árbol de accesibilidad y rotación a fuente 200 %.

## B2 — Reutilización
Reusar Sql16DevRecipeSaveHost, Undo canónico con correlación Workspace+Reality, gate/pin nativos, grants, historial y pruebas Android afectadas. No duplicar coordinadores, habilitar el Undo genérico ni importar código/dependencias de otra app.

## B3 — Decisión
Autoridad explícita para Undo de preparación; no deriva de lectura, recetas o del solo permiso para preparar. Localizar un contexto original COMMITTED mediante recibo y PK autenticados y exigir operación preparada nativa + receta exacta; prohibir usar este botón para Undo de compras, stock genérico o autoridad ajena. Review, Approve, Confirm separados; ante incertidumbre sólo reconciliar un recibo exacto.

## B4 — Rutas exactas y aceptación
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevRecipeSaveHost.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevKitchenPreparationOperator.kt
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W05KitchenDevPreparation.kt
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W05KitchenDevPanel.kt
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5KitchenSurface.kt
- v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/S4W05KitchenPreparationAndroidTest.kt
- .github/workflows/faro-v5-s4-w05-a3c1-kitchen-undo-ux-android.yml
Android API35 a fuente 200 %, Undo real una vez, restaurar exactamente los dos lotes, conservar recibo fuente y mostrar compensación/recibo nuevo. Verificar ocultación cuando no hay grant, intento repetido no duplica, árbol AccessibilityNodeInfo (etiquetas y acción focalizable) y rotación/scroll. No confundir prueba semántica con audio TalkBack ni G15.

## B5 — GO condicionado
No UI Apply fuera de aislado/DEV, ni si stale o desconocido. Validar grant, epoch, puntero, receipt, tipo de operación y referencia viva. Cierre A3C1 automatizado sólo si las pruebas originales prueban la superficie y las limitaciones de accesibilidad se declaran; A3D exigirá cadena auténtica de compras, recepciones, inventario, Cocina, Undo y restauración de cinco almacenes.
