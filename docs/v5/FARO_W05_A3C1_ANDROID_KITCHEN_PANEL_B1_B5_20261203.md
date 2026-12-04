# A3C1 · Cocina auténtica de lectura y fuente 200% dentro de SmartCompra
Unidad S4_W05_A3C1_ANDROID_AUTHENTICATED_KITCHEN_PANEL, base 60bb7322ebfde0e9e4ee848b902e6a0433779d1a. No READY. Alcance: panel Android de lectura; formularios de mutación requieren otro grant activo y otra verificación.

## B1 — Evidencia
A3A2 fins, A3B0, A3B1 y A3C0 cerrados en backend Linux. La plataforma y el transporte real de puntero pasaron 2/2 API35 y 6/6 regresiones Linux. SurfaceHost ya inserta Stock en el root SMART_COMPRA sin destino nuevo. Falta montar el root SQL16 real del dispositivo y mostrar Cocina con admisión propia, no tarjetas simuladas.

## B2 — Reuso
A3C1 B1–B5 histórico y P03 V4.4 diferencial sin copiar V4.4. Reusar FaroV5V2CoreDevActivity, policy paquete/UID/foreground, Compose StockReadSurface, algoritmo A3B0, FileDevRootLease y transporte Android. Reusar gestos y comprobación API35 font200 de la CI Stock. La admisión de lectura no se hereda como permiso de operación.

## B3 — Alternativas
No mock UI, no root Cocina global, no leer puntero/pin de la propia copia como autoridad ni transferir pin Linux entre filesystem. Exportar imagen pre-cutover autenticada y digest externo desde fixture JVM de prueba; empaquetarla sólo en APK de instrumentación, extraer nombres exactos bajo raíz privada de prueba; ejecutar cutover nativo en Android y acuñar pin local, sembrando recetas y menús con Review/Apply nativo real, no recibos insertados. Aplicación DEV abre sólo a partir de expectativa registrada por el provisionador confiable; si falta, DENIED. Mantener read-only, revocar en pause/recreación y no publicar resultados tardíos.

## B4 — Rutas exactas
- v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household16KitchenPlanningRead.kt
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5KitchenSurface.kt
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5SurfaceHost.kt
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W05KitchenDevPanel.kt
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevActivity.kt
- v5/maintenance/build.gradle.kts
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/S4W05KitchenAccessibilityAndroidTest.kt
- .github/workflows/faro-v5-s4-w05-a3c1-kitchen-android.yml
Panel Cocina como hijo de SmartCompra: recetas, menús, faltantes estimados y estados de preparación/historial genuinos, 200%, scroll y encabezados. Preservar raíz y admitir sólo appId/UID/debug/foreground/V2 OFF; mover UI REAL con datos ya autorizados, no despliegue stock ni mutaciones desde la vista. Prueba exacta original API35 en emulador, sin teléfono ni producción.

## B5 — GO lectura condicionado
Prueba nativa: fixture externo acotado/ticket, pointer y seal revalidados bajo owner real; después de cortar SQL15→16 en Android y pin local, generar SAVE y PLAN canónicos con recibos. App muestra receta, menú y faltantes desde una misma snapshot auténtica a fuente 200%, y pierde visibilidad o autorización tras salir. No mostrar datos ajenos, no duplicar root/menu, ni abrir escritura por mirar. Si falla el cutover o la construcción de fixture, corregir antes de certificar; sin fallback por Path o mock. A3C1 global sigue abierto hasta Review/Confirm y formularios activos, A3D independiente.
