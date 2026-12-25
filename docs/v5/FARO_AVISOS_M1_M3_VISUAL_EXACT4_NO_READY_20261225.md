# Avisos · M1 propuesta de producto / M3 exact4 NO READY
25/12/2026. Base c836478c11643ffba0114474b4d145798a7a2718, Objetivos M6 CLOSED_SCOPED_DEV, guardia 51820783960 SUCCESS, writer RELEASED 5018. M1 propuesta, NO aprobación M2 aún, ninguna ruta funcional autorizada.
## M1
Bandeja secundaria de avisos, no pantalla raíz ni nuevo owner; entrada desde campana ya existente en Inicio (Inicio congelado) y navegación D14 intacta. Tema claro/oscuro, tarjetas y tokens D25, contador de página autorizada (atención e informativos, no añadir nivel rojo/naranja ni estados no presentes en owner), filtros Todos/Atención/Informativos, resumen local solicitado, cobertura completa de **fuente autorizada** o parcial, error/no consulta diferente de vacío real. No ordenar por fecha inferida, fuente/fecha inexistente no se inventa. Aviso privado siempre redacted. No marcar visto, descartar, enviar notificaciones o escribir; lectura únicamente mediante gesto autorizado posterior M4. En visual M3 normal sin puerto no hay muestras, contador ni acción habilitada; preview inyectado en prueba únicamente. En boceto las herramientas superior de demo y conmutador tema/fuente son de prototipo, no UI final. Cabecera/navegación canónica existente se conserva (icono bell y back ilustrativos, sin nuevo destino o acceso).
Archivos docs/v5/product-design/avisos: HTML offline ejecutable, PNG dibujados (no capturas de Android ni navegador), script render, smoke Node VM PASS para denegación, filtros, resumen explícito, revocación, vacío/parcial, toggle tema/fuente. Playwright intenta Chromium pero binario de entorno ausente, browser layout NOT_RUN, 200% Android NOT_RUN; script de prueba navegador conservado, no declarar PASS de layout. SHA256:
cea825ba087634bed00452101586d34e2502c0e367345914b8dc624463ef9752  avisos-m1/FARO_Avisos_M1_prototipo.html
0d8aee212ed0d77d82e157fed45beff305d5c95376e565e825af11507aef9b45  avisos-m1/FARO_Avisos_M1_light.png
7a8ef8431fb1478dd434a0e06e3944aad49ef3cb04a9cafff506533ef78f760f  avisos-m1/FARO_Avisos_M1_dark.png
e68d17eb715b479efb5dec6d4ebe1f14382630be6d16af77cdbf00c130823531  avisos-m1/FARO_Avisos_M1_denegado.png
91d8363fb521d1c99302a6d0dff26a4fb077241ec6c152ac12856866b21ab87d  avisos-m1/render_m1.py
55dcd5cc74267e3fd5f49a4786ca464a5210bedcb3765cd277e461cdda6e2c3e  avisos-m1/test_m1.js
70b6fdaf507f39894aa71f2947aad1d3230901b5a3318ab47c2f512eb0c7ba7b  avisos-m1/verify_render.py

## B1
Reutilizar X02 B7 PASS scoped 2/2, CI 43148847125, docs/s3-night/S3_A5_7_X02_AUXILIARY_AVISOS_B7_PASS_20261112.md. AUXILIARY_NOTICE grant propia, AP35, pin/generation/ABA y revocación. No repetir X02. Existing FaroV5ActiveAvisosBindingFactory reduce owner OPEN y no DISMISSED, deduplica, orden NEEDS_ATTENTION primero + clave estable, máximo100, redacción sensible; REQUIERE_ATENCION/INFORMATIVO exclusivamente. M3 preserva contrato, no cambia W03.
## B2
ProductFirst launcher no monta avisosReadPort; shell AVISOS apunta pantalla genérica. Visual ProductFirst sólo en rama s4/productVisual, reutilizar FaroV5PresentationTheme, ProductCard/ProductTabs y semáforo textual. Preservar pantalla legacy y W03 reviewed attention; M3 preview exclusivamente de tests, no fuente falsa. No nueva autoridad, no root, no datos reales. M4 lectura explícita se audita por unidad separada; ahora BLOCKED.
## B3
Reutilizar patrón Asuntos/Objetivos M3 y tokens FaroV5ProductPalette, Diseño System V1 y M1–M6. Diferencial R1 presentación, sin reconstruir owner ni motor. No autorizar egress/OS delivery/attention. No pedir nuevos servicios.
## B4 exact4 NO READY
Unidad S4_PRODUCT_FIRST_AVISOS_M3_VISUAL_DEV. Candidato sujeto a aprobación humana explícita del diseño M2 y estas cuatro rutas:
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5AvisosSurface.kt
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ShellNavigation.kt
- v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4AvisosM3ProductAndroidTest.kt
- .github/workflows/faro-v5-product-first-avisos-m3-android.yml
No código hasta guard documental SUCCESS, decisión M2 y READY separado. No tocar Activity/SurfaceHost/Inicio/Finanzas, lógica owner, Chat u otros hosts. Si necesita quinta ruta STOP.
## B5 candidato
Android API35 ProductFirst normal launcher campana existente a Avisos y regreso, sin datos ficticios/contador cero/grant ni write; preview autorizado por prueba: filtros, prioridad semántica/color (amarilla/violeta, gris denegado), resumen parcial/completo, redacción, vacío real, sin seen/dismiss ni acciones externas. Fuente 100/200 claro/oscuro, scroll/reflujo y capturas XML originales por SHA. Legacy sin cambio. M3 visual sólo, M4/M5/M6 pendientes. No G15, W11, producción, Auto/Noche, datos reales, APIs pagas. No READY por este documento.
