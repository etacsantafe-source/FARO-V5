# A3C1 · Operador Android de recetas y menús DEV

Unidad S4_W05_A3C1_ANDROID_RECIPE_MENU_OPERATOR_DEV; base d71a280e5d3af7fd14a07f6684da1710d0c33f58; todavía sin READY.

## B1 — Evidencia
B7 panel auténtico Android, API35 fuente 200 %, cutover + pin locales y dos recibos nativos. CI 47234962375. A3A2 nativo cubre guardar, editar, borrar, planificar y cancelar, cada uno con revisión y recibo. Al panel le falta operar desde sus formularios sin tomar autoridad de lectura. La preparación material consume stock y queda en un paquete siguiente con lotes, NO se habilita aquí.

## B2 — Reutilización
Contratos canónicos A3A2 y root custodial SQL16 de P1/P2, consulta verificada de A3B0, Review/Approve/Apply y reconciliación idempotente del host de receta, semántica ya validada del panel de Cocina. No copiar V4.4 ni crear un segundo coordinador de Apply.

## B3 — Alternativas y frontera
Usar handoff explícito de operador distinto del ticket de lectura, mismo root/operación/puntero/sello/pin/UID, conversación seleccionada, foreground y epoch local. Exponer sólo comandos tipados de receta/menú con referencia/revisión exactas; la UI recibe campos y un token opaco, nunca proveedor de permisos, rutas, epoch o host. Tres pasos independientes (borrador, aprobar, confirmar); reconciliar resultado dudoso sin repetir material. Denegar al perder admisión o cambia selección. Sin privilegios de preparación, consumo, sobrantes o finanzas. Sin restablecer permisos al recrear.

## B4 — Rutas exactas y pruebas
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevKitchenOperator.kt
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W05KitchenDevPanel.kt
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W05KitchenDevOperator.kt
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevActivity.kt
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5KitchenSurface.kt
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5SurfaceHost.kt
- v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/S4W05KitchenAccessibilityAndroidTest.kt
- .github/workflows/faro-v5-s4-w05-a3c1-kitchen-operator-android.yml
Emulador API35 fuente 200 %: pulsar acciones reales en SmartCompra y comprobar recibos SQLite, confirmar que revocación y ticket de sólo lectura no mutan ni permiten Apply. Mantener regresiones del panel más pruebas de operador.

## B5 — GO condicionado
Permitir sólo CREATE/EDIT/DELETE de recetar y PLAN/CANCEL de menú en base DEV admitida. Validar revisión, identidad, epoch, principal y deny-by-default; operación cancelada o revocada no escribe Reality; usar verificación de recibo B7, jamás suponer COMMITTED al ver aprobación. C1 queda abierto a preparación real, histórico detallado y provisión APK de aceptación. SQL16 productivo, V2, pagos, stock real, Apply ampliado, Auto/Noche y G15 OFF.
