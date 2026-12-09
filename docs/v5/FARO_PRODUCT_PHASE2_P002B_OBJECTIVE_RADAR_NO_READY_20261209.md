# P0-02B · Radar de Objetivos ProductFirst DEV · propuesta diferencial

Unidad propuesta `S4_PRODUCT_FIRST_F2_P002B_OBJECTIVE_RADAR_PRODUCT_DEV`. Base `1a8207d22714d08e7f4c3aa62c35c52f7a530b9d`, guardia 48292382427 SUCCESS. **DOC_ONLY / BLOCKED / sin READY. B6, CI funcional y B7 NOT_RUN.** P0-02A no se repite.

## B1 · Evidencia del HEAD
El launcher ProductFirst abre `faro-product-first-dev-root` bajo noBackupFilesDir y el host sólo monta Workspace/Search con WORKSPACE_ONLY. El bootstrap ordinario no equivale a una generación Planning8/W09 material autorizada; el read de Reality devuelve detalles canónicos o sus defaults, no demuestra origen ni permiso de Radar. No migrar el root de Chat ni montar federación como atajo. ProductFirst agrega kotlin de v2CoreDev, no sus assets/jniLibs: el aprovisionamiento W09 y su allowlist de paquetes no ofrecen datos a ProductFirst. La Activity W09 es de otro contrato. `FaroV5RadarPanels` hoy elige un puerto compartido antes de saber si puede consultar; retornar null al ejecutar begin(Chat) dejaría un botón inútil.

## B2 · Comparación y reutilización
Usar V4.4 sólo como referencia histórica P02/P03 de UX; no importar runtime ni registros. Reutilizar el motor de cobertura W09, custodia read-only de `observePinnedSyntheticDeadline`, enroll/verify existentes, publicación nativa no-replace y pruebas de P0-02A. Reusar reglas W02 de día civil, fuente y revisión canónica, no el ticket ni acciones de Review/Apply. El transporte existente de W09 mantiene exactamente la allowlist anterior; la entrada ProductFirst nueva se comprueba por paquete/UID/API/debug/flags, sin agregarlo a la allowlist general.

## B3 · Alternativas
[Android multi-window](https://developer.android.com/develop/ui/views/layout/support-multi-window-mode): puede haber más de una Activity RESUMED; se requiere pérdida de top-resumed, no sólo onPause. [SQLite atomic commit](https://www.sqlite.org/atomiccommit.html): una lectura aislada no reemplaza las garantías de publicación y custodia; reutilizar mecanismo de owner, no copiar SQLite durante un acceso ni escribir files de control manualmente. Descartados: adopción de raíces, migración del Chat para simular origen, fixtures de instrumentación como autoridad, habilitar un listener general W09 o mock como evidencia material. Investigación, no verificación Android.

## B4 · Paquete propuesto
ProductFirst DEV únicamente. Imagen de build con prefijo, operación, identidad de generación, raíz, nombre de asset, sello y digest propios; exportador build-only genera registro de Objetivos sintético (sin Finanzas, Asuntos, Cocina ni SmartCompra sembrados). Registrar pin ligado al manifiesto con Keystore local; verificar digest, root lease, puntero completo y pin; no adoptar ni reparar una raíz incompleta. La autenticación no concede lectura. Reutilizar custodia de Objective único elegido por contrato y no exponerse a selectors arbitrarios ni a otros owners. Únicamente Inicio: gesto explícito de consulta de Objetivos, top-resumed y ventana activa; invalidación al cambiar de destino/instancia, perder foco/foreground, cerrar o si falla el fence. Revalidar antes/después del read, y emitir invalidación observable si el resultado ya se renderizó. No trabajo de disco en main, no búsqueda automática. Usar el coordinador con sello/ventana de frescura y tope cuatro; snapshot auténtico de una fuente da PARCIAL, ausencia/daño/revocación nunca equivale a cero. Chat conserva texto pasivo y no hereda el permiso. No habilitar otros owners, writes materiales, producción ni W11/G15.

Rutas funcionales candidatas, literales, sujetas a autorización humana exacta, guardia y READY separado:
1. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFirstDevActivity.kt`
2. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductObjectiveSyntheticEnrollment.kt`
3. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductObjectiveRadarPort.kt`
4. `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5Sql16AndroidNoReplace.kt`
5. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevSyntheticEnrollment.kt`
6. `v5/maintenance/build.gradle.kts`
7. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt`
8. `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5RadarPanels.kt`
9. `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4P002BObjectiveRadarAndroidTest.kt`
10. `.github/workflows/faro-v5-product-first-p002b-objective-radar-android.yml`

La CI dirigida compila el transporte existente en jniLibs y genera assets en el source set ProductFirst exclusivamente, sin cambiar Gradle app ni commitear binarios. Feature deshabilitada si faltan los assets autorizados; no aprovisionar en apps ajenas. Si el contrato no cabe aquí sin cambiar guards/owner o entra en conflicto con el empaquetado, STOP y revisar alcance; no ampliar READY por inferencia.

## B5 · Matriz adversarial propuesta
- B01: APK target (no androidTest) ProductFirst API35 sin INTERNET, un launcher, assets propios, sin procedencia W09/W10; sin assets: A pasivo y raíz ausente.
- B02: abre Chat existente y borrador intactos; antes del gesto no se materializa raíz ni hay título/resultado protegido. Tras gesto, señal ÚNICAMENTE de una fila SQLite auténtica de Objetivos, fecha/revisión verificadas y cobertura PARCIAL. Chat/Matter/otros owners no adquieren el botón o datos; regreso pide nueva admisión.
- B03: revocar durante consulta y después de render; validar top-resumed con ventana real donde sea viable y documentar método. Pausa, cambio de Activity/destino y rotación limpian; respuesta anterior no gana una carrera con el nuevo gesto.
- B04: origen/manifest erróneo, archive digest o pin alterado, mismo generationId con otra secuencia, raíz preexistente/parcial, lease no disponible: falla cerrado, sin reparación automática, sin dato ni segunda materialización.
- B05: fixture de fecha civil estable, observación vencida/ausente sin falsos positivos, ningún Apply ni cambio de las filas originales antes/después, fuente 200%; comparar ruta default W09 y ProductFirst A sólo en deltas afectados. XML originales por SHA, y evidencias de APK y sus permisos.
- B06: navegación y ciclo de vida obligatorios, probar que un null/resultado antiguo no se cachea. Pruebas no ejecutadas en esta auditoría.

**Continuidad:** no hay autorización para heredar una copia de W09. Antes de escribir: aprobación exacta y READY propio tras guardia; luego preflight diferencial, B6, CI y B7. P0-03 sigue independiente en preparación: el `overview()` W01 llega a reconciliación UNKNOWN; sólo usar una proyección read-only W08 por cuenta/moneda, nunca dicho overview. P0-04 requiere P0-03 y conserva su puerta de escritura.
