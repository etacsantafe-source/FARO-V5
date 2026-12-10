# Producto Primero · G5A · recorrido integrado offline y reapertura del recibo

Base exacta `8ceb66de1622bde8f252540c6bec3c4c5898de2a`; guardia 48447761053 SUCCESS, writer observado RELEASED 3819. Unidad propuesta `S4_PRODUCT_FIRST_F2_G5A_OFFLINE_JOURNEY_DEV`; TEST_ONLY, **NO READY**, B6/B7 NOT_RUN. No cierra P0 ni G6. Conserva el permiso actual BLOCKED sin rutas.

## B1
El mapa `FARO_PRODUCT_PHASE2_P0_EXECUTION_MAP_NO_READY_20261208.md` separa G5 automatizado y G6 físico. La evidencia aislada existente se reutiliza: P0-01A Chat (API35 6/6), P0-01B/B2 recents (48280432687), P0-02A cobertura (48290749374), P0-02B Objetivos solo Inicio (48367024306), P0-03B ventanas (48389315465), P0-04C2 presupuesto (48444697661; 4 JVM + 1 API35). El caso C2 ejercitó recreación de Activity, no relanzamiento del proceso. Falta probar que el recorrido completo funciona en **una misma instalación** sin fixtures que creen chats ni permisos desde instrumentación, y que el recibo original reaparece tras detener y relanzar el proceso.

El plan Finance P0-04 conserva alta de cuenta, gasto y transferencia como pendientes de producto. El presupuesto no los certifica ni concede más permisos. Los criterios P0F-W01 y W06 no se marcan cubiertos por G5A; la aceptación integrada final tendrá que reconciliar esa cobertura. Un posible trabajo posterior en W01 (aserción histórica sobre transferencias) queda separado.

## B2
No usar datos, permisos, paquetes, navegación de V4.4 ni W11 como evidencia de ProductFirst. Reusar sólo las anclas del launcher propio y de sus suites: acción **Empezar una conversación**, editor local, drawer, Inicio, la consulta explícita de Objetivos, Finanzas y los controles `p004c2-*` de P0-04C2. Reusar importación de los tres assets sintéticos (Objetivos, Finance READ_ONLY y Finance budget write) y el publicador DEV existente. La fixture aporta raíces sintéticas, no identidad del Chat, aprobación ni recibos.

## B3
[ActivityScenario.recreate](https://developer.android.com/reference/androidx/test/core/app/ActivityScenario#recreate()) destruye y recrea una Activity; no prueba muerte de proceso. Usar dos invocaciones de instrumentación Android sobre el mismo APK, con `am force-stop` y comprobación de proceso entre fases según [Android Debug Bridge](https://developer.android.com/tools/adb#am). Preservar los dos XML originales en directorios separados antes de cada nueva invocación; si el runner borra los datos, falla el caso, no se crean datos para superarlo. Descartar sleeps como condición de éxito y pilotos en un teléfono físico. No agregar dependencias ni permisos.

## B4
G5A, sin cambios de código de aplicación ni de guardias globales. Rutas literales (2):
1. `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4G5AProductOfflineJourneyAndroidTest.kt`
2. `.github/workflows/faro-v5-product-first-g5a-offline-journey-android.yml`

- Fase 1: instalación limpia en API35 a fuente 200%, red del emulador desactivada y APK sin INTERNET. Entrar por launcher ordinario. Crear un Chat y enviar un marcador sintético desde la interfaz; volver por drawer. En Inicio, comprobar estado sin grants y admisión explícita de la señal de Objetivos sólo allí. En Finanzas, consultar la fuente READ_ONLY en ventana distinta sin autorizar escrituras. Volver a Chat, confirmar que conserva su mensaje, y regresar a Finanzas para ejecutar Review y Apply explícitos del límite ficticio. Comprobar un recibo asociado a ese Chat, sin doble Apply ni movimiento económico.
- Antes de fase 2: conservar los primeros XML, registrar PID de fase 1 y SHA de APK, detener sólo el paquete ProductFirst DEV en un dispositivo cuyo serial/API fueron verificados, no limpiar datos ni cambiar versión. Probar nuevo proceso y nueva sesión. La fase 2 no puede sembrar, recrear ni volver a aplicar para obtener el valor esperado.
- Fase 2: exigir el mismo Chat/mensaje y el mismo ID de recibo tras reapertura explícita, sin botón para reaplicar. Verificar root de lectura separado, revocación de la cobertura Radar al perder foco y ausencia de permiso por mera navegación. Si hace falta comprobar filas SQLite, usar observación de prueba luego de las acciones, no inyectar puertos, owners, receipts ni rutas de bypass. Los comprobantes del runner vinculan ambos XML a la misma instalación y el mismo SHA.

## B5
Negativas mínimas: sin permiso Radar no afirma que está todo bien; cambiar de destino no hereda grants; consultar Finanzas no crea presupuesto ni recibo; aprobación no equivale a Apply; ausencia del recibo original tras relanzar falla sin repetir Apply. Probar el launcher sin reflection de escritura, gestos evaluados contra el destino visible, efecto y recibo exactos, estado offline y cero efectos fuera de DEV. La CI debe certificar dos XML originales, las identidades de ambos procesos y una APK. El caso no certifica TalkBack hablado, G15, aceptación humana, alta/gasto/transferencia ni una matriz P0 completa.

## Continuidad de P0
G5A puede validar los deltas ya certificados mientras se diseña el resto de P0-04. Separar alta/registro de gasto/transferencia según dependencias reales y preservar el permiso de sólo lectura y el presupuesto C2; no reutilizar el grant de presupuesto como autoridad de ledger. Proponer rutas exactas por paquete antes de READY y reunirlas en una sola aprobación explícita cuando sea posible. G6 permanece reservado al usuario. No cambiar main/V4.4, W11 ni Moto G15, producción, pagos, stock real, Auto/Noche, servicios pagos o Work/Codex.
