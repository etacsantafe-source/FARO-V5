# A3C1 · Confirmación de preparación e historial verificable en Android DEV

Unidad S4_W05_A3C1_ANDROID_PREPARATION_AND_HISTORY_DEV; base 18fd7d040ac5fe3a28f9ec086f652ad5289fe45f; todavía sin READY.

## B1 — Evidencia
A3B1 B7 nativo: validación por lote, atomicidad multiingrediente, insuficiencia y recuperación; A3C0 sobrantes medidos B7; A3C1 Recipe/Menu B7 API35 con gestos explícitos, recibos y revocación. Falta exponer preparación humana e historial de estados dentro de Cocina, no de otra raíz.

## B2 — Reutilización
Host SQL16, recibos/Undo ya aprobados y snapshot combinada A3B0. Reusar UI autenticada y semántica a fuente 200%, política app/UID/foreground, pin local, tests de no stock y revocación. El grant de recetas o lectura nunca habilita consumir o medir.

## B3 — Decisión
Añadir admisión propia Prep sólo para menú/receta/lotes explícitos y misma generación+ledger; aprobación posterior a la revisión y Confirm independiente. Historial derivado de las filas y recibos canónicos, distinguir preparado/deshecho y no convertir proyecciones en existencias. Recuperar sólo recibo, nunca reaplicar a incertidumbre. Abrir sólo raíz privada DEV auténtica; sin menú inicial preseleccionado por IA.

## B4 — Rutas exactas y aceptación
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevKitchenPreparationOperator.kt
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W05KitchenDevPreparation.kt
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W05KitchenDevPanel.kt
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevActivity.kt
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5KitchenSurface.kt
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5SurfaceHost.kt
- v5/maintenance/build.gradle.kts
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/S4W05KitchenAccessibilityAndroidTest.kt
- v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/S4W05KitchenPreparationAndroidTest.kt
- .github/workflows/faro-v5-s4-w05-a3c1-kitchen-preparation-android.yml
API35: montar cutover y pin reales. Seed de lotes de prueba separado, declarado como fixture y nunca evidencia A3D. Si el fixture se arma fuera del dispositivo, usar UID observado en ese emulador y principal exacto; empaquetar únicamente en APK androidTest, conservar caso sin stock. Probar revisión por lote, no mutación preconfirmación, acto real de consumo atómico con recibo, historial y revocación. No camuflar SQL insertado de prueba como compra real.

## B5 — GO condicionado
Sin grant de preparación o si cambia owner/puntero/ledger, ningún Apply. Evidencia original y adversarial antes de B7. Recetas/menús existentes conservados; no mutar pagos, finanzas, stock de usuario, producción ni G15. A3D deberá usar compras y recibos auténticos vinculados a la misma cadena, cinco almacenes y FBS2v13, no los lotes precargados de prueba.
