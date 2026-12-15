# FARO V5 — D01 M4.1B: auditoría de estado de módulos y divulgación
14/12/2026 local. Base 44b6808ba91ac5f080110d24e35dad972c771ba1; guardia 49443190296 SUCCESS; M4.1A PASS DEV, código d84415e52307cca8846584eabe776d14279c2de3. R3 visual cerrado; decisión FARO_D01_M4_ICON_STATE_APPROVED_20261214.md. D0 documentación; no READY.

## B1 — evidencia vigente
- FaroV5HomeIndicators.kt blob 9e61f4fcf3e40554a47d5799a03895fe6c742686, 90–110 count/fecha/canonicalSource, no gravedad; 128–147 null sin port, invalidación; 198–243 accesos y Panorama; 408–469 destino opcional/Sin acceso; 473–516 valores financieros No disponible, sin snapshot Home autorizado; 519–548 counters desconocidos. Iconos primary.
- FaroV5ShellNavigation.kt blob a2d5ee61e9adf763772c221462abe38793fcac40, 110–125 destinos sin Cocina/Planificar/Agenda, 257/260 ports opcionales, 510–558 barra Inicio/Chat/Finanzas/Más, 768–798 variante 200%, 836–889 drawer, 976–985 iconos por destino. Selección independiente de gravedad; no proyección de estado.
- FaroV5ProductFirstDevActivity.kt blob a8fb2febd2b04920dd80105d73bf63bd6b271859, 128–204 monta Workspace, Radar Asuntos/Objetivos y Finanzas por destino, no homeReadPort/activityReadPort/avisosReadPort/kitchenReadState/syntheticKitchenViewFactory. 213–274 revocación foco/pausa/destrucción. SurfaceHost 92–135 ofrece seams, no implica montaje.
- FaroV5ProductMatterRadarControls.kt 30–109 y FaroV5ProductObjectiveRadarPort.kt 27–110: gesto, Home-only, 60s, custodia, exclusión entre fuentes. Seis asuntos seleccionados y un objetivo DEV, no población íntegra del módulo. RadarReadCoordinator 11–55/68–130: cobertura, fact.priority, maxAge, dedupe, top4; resultado no es grant. M4.1A no autoriza publicación fuera del panel vigente.
- FaroV5ProductFinanceReadView.kt blob d9442802fa921a4fe64d104ea3400ae3df47e006, 108–166/209–241: consulta explícita por cuenta/moneda/ventana, destino visible, 30s. No saldo total, dinero libre 30d ni estado global compartible.
- FaroV5HomeReadCoordinator.kt blob fbca98510e8dd16f2dd7dd30f83ec384575f66ca: revalida stamp por owner y count, default emptyFlow no garantiza revocación. FaroV5HomeReadinessInvalidations.kt blob 05f4f6a9213c42f880512a36277f6d9e7140f628: readiness no equivale a ACL; Auxiliary/pointer tampoco suplen ACL independiente. FaroV5RealityTimedActivityReadSource.kt 49–68: grant y sin count Home hasta todos los owners. Activity historial no gravedad.
- FaroV5KitchenSurface.kt blob c7f4ff3acd13a465c9180c05af09ea179e31c31a 29–41 Loading/Hidden/Ready; Ready no prueba normalidad. FaroV5W05KitchenRadarRead.kt blob 6ff3ce98cfbd1261e39928768ff5c0fbb1f4b5d3, variante V2CoreDev con ticket y ATTENTION de hecho, no global ProductFirst. FaroV5AvisosSurface.kt blob 28115d4aa1a091f70f3bd6f23cde81eb60be50f0 32–65 importancia por ítem y port Auxiliary, 95–133 invalidación/revisión; no montado ProductFirst.

## B2 — matriz
| Componente | Real hoy | Brecha |
|---|---|---|
| Cocina acceso/Panorama | Sin acceso | Destino y owner DEV |
| Planificar/Agenda | Sin acceso | No asumir mismo owner; conectar contratos |
| Finanzas acceso/Panorama/barra/drawer | Destino, valores Home No disponible | Resumen autorizado moneda/ventana y estado |
| Tareas/Asuntos acceso/pendientes/drawer | Destino, count desconocido, Radar Home por gesto | Estado de módulo con alcance propio |
| Objetivos drawer | Destino, Radar Home por gesto | Estado de módulo autorizado |
| Compras Panorama/drawer | Destino SmartCompra | Owner y estado |
| Avisos/Actividad/Guardados | Destinos, counters desconocidos | Ports/grants y estados separados |
| Inicio/Chat/Más | Navegación real | Identidad/selección, no owners agregadores |

## B3 — solución propuesta
Separar identidad (violeta, selección independiente), disponibilidad (gris sólo donde ya expresa Sin acceso/No disponible) y gravedad (owner con alcance de módulo y divulgación aprobada). No deducir normalidad por falta de hallazgos, count, Ready, saldo positivo o selección; no inventar rojo/verde. No trasladar Radar al shell ni instalar lector automático transversal. Futuro contrato mínimo tipado por módulo: sin títulos/importes/IDs, población/horizonte/cobertura, evidencia/versión owner, tiempo/caducidad, stamp y destinos de divulgación explícitos. Única proyección efímera compartida exclusivamente por superficies autorizadas, sin store, rememberSaveable ni caché después de revocación; invalidación owner/ACL/generación/TTL/foco/navegación según grant. Distinguir desconocido de normal comprobado; rojo/verde sólo por reglas del owner. Nuevo grant requeriría decisión humana y auditoría propia R3. Ninguno se autoriza aquí.

## B4 — candidato opcional, no READY
S4_PRODUCT_FIRST_D01_M4_1B1_EXPLICIT_UNAVAILABLE_ICON_DEV, R1, exact3 candidato:
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5HomeIndicators.kt
- v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4UXD01HomePriorityAndroidTest.kt
- .github/workflows/faro-v5-product-first-ux-d01-home-priority-android.yml
Gris contrastante sólo en iconos de Cocina/Planificar/Agenda Sin acceso, valores financieros No disponible y counters null. Count disponible vuelve a identidad violeta sin afirmar gravedad. Mantener textos, fondos, layout, acciones y selección; no cambiar shell ni Radar M4.1A. Icono global Finanzas sigue identidad, no afirma estado. H06 ambas escalas con píxeles/contraste y textos, H01–H05/N02/N03/N05 regresiones; activar sólo unidad propia exact3, fixtures normales, no exigir perfil M4.1A opt-in fuera de esa unidad. Requiere preauditoría final, autorización propia, guardia y READY. No cierra sincronización global. Recomendación para evitar retrabajo cosmético: integrar disponibilidad y estado al conectar cada módulo, y cerrar M4.1B después; candidato independiente opcional por decisión humana.

## B5 — aceptación y STOP
No READY de gravedad global: faltan contratos por módulo. Probar fuente y permiso legítimos por destino, normal comprobado, atención/prioridad, rojo/verde sólo si existen, transición y retorno, desconocido/error/caducidad, denegación/revocación, generación/ACL/foco y regrant; sin lectura por render, fuga a Chat/barra/drawer ni caché; iconos coherentes dentro de permiso, no sólo color, contraste >=3:1, 100/200 claro/oscuro, selección independiente. Mantener R3 y M4.1A. Recomendar siguiente recorrido READ_ONLY Finanzas resumen/dinero libre; luego Cocina/Planificar/Agenda, Compras, Actividad/Avisos/Guardados, Asuntos/Objetivos donde corresponda; estado se integra con cada contrato. No frenar otras conexiones por colores. M4.1B y M5/M6 global abiertos.

## B6/B7
NOT_RUN. Sólo documentación, permiso BLOCKED; sin main/V4.4/G15/W11/producción/Auto/Noche.
