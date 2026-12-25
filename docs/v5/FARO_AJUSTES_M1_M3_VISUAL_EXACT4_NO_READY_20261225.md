# Ajustes M1 — propuesta ProductFirst DEV · NO READY
Fecha 25/12/2026 ART. Base Agenda B7 M6 guardia 51866821703 SUCCESS 084e00b6667f5f0f7ebad43cbd9a78cb178841b5. M1 propuesta, M2 requiere aprobación del diseño y rutas exactas. Sin B6/READY ni ejecución de Ajustes.
## B1 · objetivo
Ajustes simple, mismo Design System V1, tema oscuro/claro, accesibilidad 100/200, navegación existente en Más. Apariencia, privacidad/datos, IA local/offline y estado real; no nueva pantalla raíz ni cambios de navegación primaria.
## B2 · delta real
N-039 existe: PresentationControl.kt define settings.presentation.read/settings.theme.set (auxiliary mutation), modo SYSTEM/DAY/NIGHT, revisión, idempotencia; PresentationPreferenceStore.kt implementa persistencia de tema, tests de unidad; no consumidor ProductFirst. revealAmounts default false, operación de visibilidad no implementada ni autorizada. FaroV5PresentationTheme usa isSystemInDarkTheme y varios wrappers compartidos: no prometer preferencia de app hasta M4 validado. Manifest ProductFirst elimina INTERNET, actividades de IA legacy, receivers/services/providers, instalación y alarmas; no reactivar. Ajustes actual es fallback no disponible en shell normal ProductFirst, legacy sólo botón IA con callback; conservar legacy sin cambios.
## B3 · reutilización
Design System V1, pantalla Agenda y D25. M1 HTML interactivo sólo prototipo; PNGs dibujados de propuesta, no capturas Android. Tema seleccionable de muestra M1; en M3 ordinario no inventar estado ni persistencia: mostrar tema del sistema y controles no disponibles hasta su conexión real; preview aislado de prueba puede enseñar selección. Fuentes/permiso describen independencia, no verifican datos de owner ni conceden autorización. IA remota/Auto/Noche OFF, no switches engañosos. Acerca de identidad/versión auténtica sólo si se puede obtener sin alcance adicional; si no, informar límite. M4 posterior revalida N-039 y estrategia app-specific tema API35 (UiModeManager/app configuration o proyección canónica), revalidar lifecycle/revocation, no refactorizar módulos congelados ni ampliar egress. 
## B4 · futuro M3 exact4 (NO READY)
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5AjustesSurface.kt
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ShellNavigation.kt
- v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4AjustesM3ProductAndroidTest.kt
- .github/workflows/faro-v5-product-first-ajustes-m3-android.yml
M3 visual: nueva pantalla local ProductFirst detrás de flag existente, entrada Ajustes en drawer, sin afectar legacy, sin nuevos owners. No tocar M4 control, Activity, almacenamiento, seguridad, Inicio ni otros módulos. M4 requiere su propio exact y READY, propuesta de tema sólo si soporte auténtico demostrado.
## B5 · aceptación propuesta
1. En launcher normal, Ajustes accesible desde Más; Inicio/Chat/Finanzas intactos; regreso y recreate seguros.
2. Diseño claro/oscuro 100/200; fuentes legibles, enlaces y objetivos táctiles, scroll; captura original.
3. Sin falsos toggles ni egress; sin autorización a fuentes y sin monto/identidad/review/Apply heredados. Preview sólo test APK, diferenciada de launcher real. M3 no declara M4.
GO condicional al M2 humano, guardia documental, READY exact4 separado, preflight CAS. B6 y B7 NOT_RUN.
## Orden
Ajustes M3/M4/M5/M6; auditoría independiente ChatGPT Sol Alta READ_ONLY sobre catálogo 180, W00–W11, P0, matriz UX, capacidades realmente accesibles en Android, permisos/Review/Apply/receipt/Undo/recovery, sin repetir certificaciones válidas; clasificar brechas reales vs restricciones DEV y exclusiones explícitas, cruces de rutas al origen, evidencia SHA/CI y criticidad. Hallazgos históricos CI y posibles regresiones se reconcilian en esa auditoría. Sólo corrección de brecha demostrada y específica. Después Inicio; APK y aceptación física por decisión humana. Sin activar producción/G15/W11/Auto/Noche, IA externa ni Work/Codex.

## Referencia visual M1
- docs/v5/product-design/ajustes/FARO_Ajustes_M1_propuesta.html (prototipo interactivo)
- docs/v5/product-design/ajustes/ajustes_dark.png y ajustes_light.png (maquetas de propuesta, no captura real)
