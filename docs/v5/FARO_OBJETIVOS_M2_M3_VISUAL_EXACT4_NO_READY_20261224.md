# FARO V5 — Objetivos M2 aprobado / M3 exact4 NO READY
24/12/2026. Base 21758e6bfc668ffd28cc70aa838f4c967f8c52ef; guardia 51679353816 SUCCESS; writer RELEASED 4925. Aprobación humana: «Apruebo diseño y M3 exact4» Sentinel_10c3fa42a18081918ab6647fe6dd9225, respuesta a Sentinel_a9d2ccb6470c8191a7b883e86140d10d.
## M2
Referencias en docs/v5/product-design/objetivos; prototipo HTML offline con números ficticios, PNG dibujados, no capturas Android. Smoke Node VM pasó navegación, diálogo ilustrativo, tema/escala, filtros, denegación; navegador y Android aún NOT_RUN. SHA256:
```
aeaed38ea75a54a378eacd786a19ef3487344abf0cbc10bdf55ee561495b7061  FARO_Objetivos_M1_detalle_dark.png
569d12ba8d1c23bc7a8cfe35c8d51c0056d764bd14823d07a904e063cd6933b4  FARO_Objetivos_M1_detalle_light.png
367928bda48c1c78f03817c2796326715a379e6b0e74ffaae167fb588d5df42a  FARO_Objetivos_M1_portada_dark.png
bb47ce98687a7b6533ebd35a005305417ffd15e675dd28133c147479dc51cc1c  FARO_Objetivos_M1_portada_light.png
a039c91d0bf783664eb5c14e888d189b54f0dcbc95bac331557a5dce9be56041  FARO_Objetivos_M1_prototipo.html
d19046db1bedc487f984d82b320918a1706a6bf768348b4aaa27ddbd7cd54365  render_m1.py
```
Portada resumen, tabs Todos/En curso/Planificados/Completados, detalle exacto, medición y unidad explícita, próximo paso almacenado, plan/historial, acciones futuras Review. Semáforo ordinal alta rojo/normal amarillo/baja verde/desconocida gris, con texto, independiente de gravedad Radar. No inferir porcentajes o prioridad, no sumar monedas. M3 no concede autoridad.
## B1
W02 global B7 DEV FARO_S4_W02_OBJECTIVES_B7_GLOBAL_PASS_20261119.md, W10F FARO_S4_W10F_SYNTHETIC_OBJECTIVE_VIEW_B7_20261205.md y W10M1–M3 exact create/Review/receipt, P002B FARO_PRODUCT_PHASE2_P002B_OBJECTIVE_RADAR_B7_20261209.md 2/2. Asuntos M6 certificado, conservar. Los tests históricos no requieren repetición sin delta.
## B2
ProductFirst actual cuenta con lectura Radar propia, no listado general ni authority por acceso al destino. SurfaceHost ramas objectivesViewFactory y syntheticObjectiveViewFactory se preservan con precedencia. M3 sólo rama OBJETIVOS genérica ProductFirst, tema visual compartido y presentación pura. Launcher común sin puerto no muestra datos demo ni 0 ficticio; acciones deshabilitadas, fuente ausente. Preview inyectado sólo por tests, nunca fuente o grant. Estados PLANNED ACTIVE PAUSED COMPLETED ARCHIVED; LOW NORMAL HIGH; unknown explícito si no disponible. Mantener Inicio congelado y demás módulos.
## B3
Patrón ya probado Asuntos M3/Design System V1 y primitivas compartidas (FaroV5PresentationTheme, ProductCard, ProductTabs, ProductAction); no duplicar owner ni dependencias. Alternativa legacy Objective host mezcla capacidades y no corresponde al launcher; no sustituirlo. Proporcional R1/R2 según protocolo adaptativo; sin cambio sensible. CI base M3 certificada, productor original una vez y API35 100/200; mismo gate. No investigación externa repetitiva necesaria.
## B4
Unidad S4_PRODUCT_FIRST_OBJECTIVES_M3_VISUAL_DEV. Exact4 autorizado:
- `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ObjectiveProductSurface.kt`
- `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5SurfaceHost.kt`
- `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4ObjectiveM3ProductAndroidTest.kt`
- `.github/workflows/faro-v5-product-first-objectives-m3-android.yml`
No tocar Activity, datos, permisos, Apply, otros hosts ni pruebas ajenas. D0 conserva M2 y auditoría; READY separado tras guardia SUCCESS. Si otra ruta necesaria STOP.
## B5
T01 launcher normal, navegar Más→Objetivos, ausente fuente sin muestras ni acciones autorizadas, retorno Chat. T02 preview explícito: estados, prioridad textual, filtros, detalle, moneda y cantidad separadas, sin métrica sin porcentaje; nuevo/editar/registrar/Chat deshabilitados. T03 denegado, unavailable y vacío diferenciados, no fuga ni conteo ficticio, selección/scroll y accesibilidad. 100/200 y dark/light capturas reales originales, XML exact SHA, preservar navegación y otras variantes. M4 requiere conexión de fuente real y autorización separada; no M6 ni G15 ni producción. B6/B7 NOT_RUN.
