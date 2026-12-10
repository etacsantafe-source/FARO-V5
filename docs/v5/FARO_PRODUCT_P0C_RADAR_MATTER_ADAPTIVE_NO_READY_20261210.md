# P0-C · Radar con múltiples señales y Asunto exacto · NO READY

## B1 · Estado V5
Base `9615cc2d6ca877bed03b591c152ea79475885faa`, guardia 48654309666 SUCCESS. B/D certificados. ProductFirst P002B lee un Objetivo sintético bajo una acción propia; no monta Asuntos. W09 E3C2C/D (CI 47524285698) ya demuestra infraestructura de Asunto exacto y Radar en otro host; no certifica Producto Primero. El coordinador V5 filtra vigencia, ordena, deduplica por factKey y limita Inicio a cuatro. Falta demostrar recorrido completo y revocación en este host.

## B2 · Delta V5
Reusar coordinador, lector exacto `observePinnedSyntheticDeadline`, montaje `FaroV5ExactMatterRadarMount` y back stack existentes. No cambiar algoritmo, esquema, writer ni consentimiento previo de Objetivos. Extensión de UI opcional, inactiva en los demás hosts. No usar grants, assets ni keys W09/W10; no consultar V4.4 (no hay migración ni compatibilidad heredada).

## B3 · Alternativas
- No cambiar la lista de apps autorizadas de W09, ni montar todo Asuntos, ni insertar señales falsas en UI.
- Perfil DEV propio con raíz/operación/puntero/pin/alias e inventario autenticados, y una lista literal acotada de Asuntos sembrados por el productor build-only. El lector exacto ya acepta Source.MATTER por ID bajo lease; no exponer un lector genérico ni listas sin filtro. Datos sintéticos sin autoridad sobre el usuario.
- Coordinar la consulta en Inicio sólo con fuentes habilitadas de forma independiente. Un resultado vigente ofrece navegación tipada por ID, nunca a partir de título, texto o parseo de evidencia. El destino Asuntos exige **otro gesto** antes de mostrar contenido de ese ID; no arrastrar la lectura de Inicio ni compartir con Chat. Reusar patrones de revocación W09 E3C2D y P002B/G5B; no reutilizar sus permisos.

## B4 · Alcance literal para aprobación
Unidad propuesta `S4_PRODUCT_FIRST_F2_P0C_RADAR_EXACT_MATTER_DEV`. Once rutas, ProductFirst DEV sintético, sin READY:
1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevSyntheticEnrollment.kt`
2. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt`
3. `v5/maintenance/build.gradle.kts`
4. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFirstDevActivity.kt`
5. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductObjectiveRadarPort.kt`
6. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductMatterSyntheticEnrollment.kt`
7. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductMatterRadarControls.kt`
8. `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5SurfaceHost.kt`
9. `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5RadarPanels.kt`
10. `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4P0CRadarMatterAndroidTest.kt`
11. `.github/workflows/faro-v5-product-first-p0c-radar-matter-android.yml`

Inicio → permisos independientes → Radar con máximo cuatro → Abrir Asunto → consentimiento específico → detalle exacto. Inicio no concede autoridad de detalle. Los destinos genéricos de Chat y Asuntos no heredan el ID ni resultados. Al salir, perder foco, expirar o invalidar raíz/generación, limpiar o rechazar. Callback y montaje del host compartido deben ser opcionales y tener comportamiento previo cuando nulos.

## B5 · Riesgo y aceptación
R3 por autenticación SQL16 y delimitación de autoridad (incluye integración R2). Android API35/200%, sin INTERNET ni datos reales. Verificar cinco o más señales elegibles con datos auténticos, orden determinista, cuatro visibles y cobertura parcial; duplicación se demuestra cuando dos observaciones del mismo Asunto autorizado llegan con la misma factKey (p. ej. seguimiento vencido y en espera si ambos criterios conservan un mismo evento), no creando hechos falsos en la UI. Si no existe observación solapada legítima, declarar insuficiente esa parte y separar la regresión con el coordinador antes de certificar. Negativas: raíz/pin/generación incorrectos, falta de uno de los permisos, ID ajeno o alterado, cambio de destino/Chat, foco y revocación, resultados obsoletos y ausencia de divulgación en Chat o escrituras. Probar identidad de la selección y destino tanto por UI como por evidencia de la fuente. Regresiones dirigidas del host compartido y del Objetivo que se modifica; no repetir W09/G5B completos. STOP si se requiere abrir contratos de autoridad existentes o rutas extra. Necesita guardia SUCCESS y aprobación humana de las 11 rutas, después READY separado. A sigue en diseño de vínculo verificable obligación-cuenta; E espera A y C. Sin G15, W11, pagos, main/V4.4, Auto/Noche ni producción.
