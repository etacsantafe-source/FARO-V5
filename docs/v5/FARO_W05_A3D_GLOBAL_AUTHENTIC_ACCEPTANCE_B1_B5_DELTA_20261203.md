# A3D · Delta para aceptación global auténtica W05 DEV

Unidad S4_W05_A3D_GLOBAL_KITCHEN_DEV_ACCEPTANCE; base 1754234895ceed87f9cf87760255f562660e5970. B1–B5 aplican junto con FARO_S4_W05_A3_A3D_B1_B5_20261128.md. Aún sin READY.

## B1 — Evidencia
A1/A2 DEV y P1/P2 certificados; A3A2 recetas/menús, A3B0 lectura, A3B1 batch/undo/crash, A3C0 medidas/sobrantes, A3C1 Android emulador certificados. El readback P2 nativo y la CI Cocina no acreditan por sí solos la cadena auténtica comprada ni el APK final.

## B2 — Reutilización
Usar origen SQL12–15 auténtico de A2E, Review/Apply y recibos de ingreso, contratos P1/P2 de captura cerrada, FBS2v13, J1+INTENT, import autenticado y pin completo. Conservar fixtures Android sólo para pruebas de interfaz (no prueba de compra). No reabrir etapas ni repetir suites históricas no relacionadas; sólo nativas de crash directamente relevantes en el mismo SHA.

## B3 — Decisión
Añadir un segundo ingrediente por compra/recepción nativas al fixture de integración A2E, reserva real SQL15, capturar cinco almacenes de copia sellada bajo lease real, preservar bytes de originales, autenticar V13 y pasar a copia SQL16 por ticket/journal/pin de verdad. Confirmar escenario Cocina con recibos reales, falta de stock cero mutación, cantidad medida + uso, Undo de uso con historial intacto y batch separado sin historial que sí devuelve ambos lotes, reinicio/reintento. No inventar plan, receipt, snapshot o compra por inyección SQL de fixtures.

## B4 — Rutas exactas y validación
- v5/app/src/test/kotlin/ar/com/faro/v5/app/S4W05InventoryGlobalDevAcceptanceTest.kt
- v5/app/src/test/kotlin/ar/com/faro/v5/app/S4W05KitchenGlobalDevAcceptanceTest.kt
- .github/workflows/faro-v5-s4-w05-a3-global-kitchen-acceptance.yml
CI global por SHA: un escenario JVM real de extremo a extremo sobre los cinco, dos regresiones nativas de crash antes/después, Android API35 fuente 200% con 6 casos afectados, original XML, APK DEV con manifiesto package v2coredev sin INTERNET, fixtures excluidos, código nativo x86_64/arm64 y SHA. No instalar Moto G15.

## B5 — GO condicionado
No declarar A3D/W05 B7 si falta un enlace de la cadena real, stock/recibos verificados, la restauración, los XML, APK o guardia. Verificar misma generación/revisión, rechazos, recobro sin reejecutar y exclusión por lease. Fallo real RED_FIX con objetivos intactos; ampliar scope sólo tras nueva auditoría si se detecta defecto. Nada productivo.
