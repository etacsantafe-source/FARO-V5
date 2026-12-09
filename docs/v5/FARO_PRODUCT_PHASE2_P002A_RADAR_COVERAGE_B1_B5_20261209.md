# FARO V5 · Producto Primero · P0-02A · Cobertura de Radar sin fuentes
**B1–B5 documental, NO READY.** HEAD auditado `cdbac7675bfcd4450ad4511f63e3f57fcc3b339c`, guardia `48282181215` SUCCESS. Unidad propuesta `S4_PRODUCT_FIRST_F2_P002A_RADAR_COVERAGE_DEV`. B6, CI funcional y B7 NOT_RUN. P0-01B no se repite. P0-02 global NO CERRADO.

## B1 · Delta reproducible
- El launcher `productfirstdev` entrega Workspace, Timeline, Composer y Search. `FaroV5SurfaceHost.install` ya recibe puertos Home/Radar opcionales. Sin puerto/fábrica ni navegación nativa, `FaroV5RadarPanel` retorna sin mostrar cobertura; los indicadores genéricos de Inicio ya muestran «No disponible» para fuentes ausentes. Una lectura de Activity existente no es un camino corto seguro: `openActivityAfterTrustedForegroundRequest` pide REALITY_RECEIPT y WORKSPACE_MESSAGE, y verifica un package distinto. No reutilizarlo para inventar un conteo ni introducir una séptima fuente Radar.
- `productFirstDev` reutiliza Kotlin de `v2CoreDev`, no sus assets. El workflow W09 E3C2D construye ZIP+properties sintéticos en el source set V2 Core, no en ProductFirst. `acceptsSyntheticEnrollment` sólo reconoce v2coredev/w11g15dev; `FaroV5W09Sql16NativeRadarReadConsent.open` requiere además la Activity concreta, identidad de instalación, foco superior y raíz sellada de la misma instalación. Extender sólo la allowlist no satisfacería ninguna de las otras precondiciones.
- El proyector W09 ya distingue UNAVAILABLE, STALE, PARTIAL y COMPLETE. Inicio tiene límite cuatro y deduplicación. No se reejecutarán pruebas de ranking en A, porque A no toca el proyector.

## B2 · Reusar sin ampliar autoridad
Reutilizar el panel contextual que ya existe en Inicio y Chat, plataforma de pruebas ProductFirst y diseño D05–D07 del shell. V4.4 sólo referencia de navegación; no copiar datos ni runtime. W09 es referencia de lectura autorizada, no prueba que ProductFirst tenga acceso. No invocar ningún lector real ni fabricar un puerto para representar un estado de interfaz.

## B3 · Alternativas
[Aislamiento Android](https://developer.android.com/privacy-and-security/security-tips) y [multi-window](https://developer.android.com/develop/ui/views/layout/support-multi-window-mode): entre instalaciones, la identidad no se hereda por compartir código; la pérdida del tope puede ocurrir sin pausa. Rechazadas: ampliar allowlist global, importar assets/raíz/credenciales de otra variante, o simular hallazgos/cero desde UI. Elegido A como reducción de riesgo visible y acotada, mientras se prepara el primer origen real de B.

## B4 · Alcance exacto propuesto
Añadir un modo de presentación opt-in al final del API de SurfaceHost, default apagado. Sólo ProductFirst lo activa. Si no hay puerto válido, fábrica ni navegación nativa y el contexto es Inicio o Chat, el panel muestra «Radar» y «Sin fuentes habilitadas» (no “todo bien”, ficha vacía, ni CTA que no puede consultar). No alterar el brazo con fuentes, el caso Matter exacto, la proyección de indicadores o los defaults W11/LEGACY. No estado persistente, tokens, root nuevo, grants, build variant, assets, datos ni permisos Android. Sin pantalla raíz. El recorrido no muestra resultados y **no cierra P0-02**.

### Cinco rutas exactas candidatas (NO READY)
1. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFirstDevActivity.kt`
2. `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5SurfaceHost.kt`
3. `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5RadarPanels.kt`
4. `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4P002ACoverageAndroidTest.kt`
5. `.github/workflows/faro-v5-product-first-p002a-radar-coverage-android.yml`

## B5 · Criterios diferenciales (NOT_RUN)
- Launcher ordinario ProductFirst, Android API35: Inicio muestra cobertura no habilitada y los indicadores sin fuente no dicen cero; volver a Chat muestra el mismo estado contextual sin botón de consulta ni resultado/falsa tranquilidad; no aparece nueva pantalla raíz. Probar ausencia de la acción nativa y de datos tanto antes como después de recrear volver al foco. Mantener entrada de Chat y sus datos.
- Verificar default sin banner nuevo en un host sin opt-in dentro del harness de prueba cuando sea viable sin tocar W11; en todo caso, comprobar rama por defecto y no etiquetar tests instrumentales como aceptación W11. Comprobar APK package manifest y que el sandbox no haya provisionado SQL16 Radar por montar el estado. Conservar XML originales y SHA; sólo CI dirigida nueva.
- Si hacen falta más rutas, STOP. Cero B6 antes de autorización exacta, guardia y READY separado. A no otorga permisos técnicos ni humanos para B.

## Próximo bloque B, todavía READ_ONLY
Primera fuente real candidata: **Objetivos**, lectura sintética sin operaciones financieras. Reutilizar proyector W09, no su ticket. Antes de fijar scope: escoger provisión de origen confiable en esta instalación (identidad, hash, operación, puntero completo, pin/sello y raíz privada propios), read grant independiente y explícito desde el destino, y revocación al salir, perder top-resumed o cambiar de sesión/generación, incluso durante/después de la lectura. Una fuente válida con cinco ausentes debe dar PARCIAL y sólo hallazgos auténticos. Incorporar Chat por referencia vigente y Asuntos exacto sólo cuando sus permisos existan; no feedback que modifique Reality. Si no cabe en un paquete sin ampliar autoridades, mantener B BLOCKED. P0-03/04 conservan sus propias puertas; Finance overview no se usa como lector por riesgo de reconciliar UNKNOWN.
