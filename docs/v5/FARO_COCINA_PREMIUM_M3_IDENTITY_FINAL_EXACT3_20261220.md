# Cocina Premium M3 — alineación final de identidad visual exact3
20/12/2026 local. Misma unidad S4_PRODUCT_FIRST_COCINA_PREMIUM_M3_DEV; alcance R1 dentro de exact7 original. Base d1372d522c983254cd24b5054a96250cbc0fb4ff, guardia 50682673578 SUCCESS, writer RELEASED 4419, permiso BLOCKED. Usuario preguntó si está en sintonía con Finanzas/Inicio y continuó tras recomendación de refinamiento agrupado.
## B1
B7 técnico 50679848567 SUCCESS, 13/13 Android y 28/28 PNG, guardia 50682673578 SUCCESS. Originales durables en informe FARO_COCINA_PREMIUM_M3_B7_REFINEMENT_PASS_20261220.md. Home recuperación 50679848589 job 156390149680 SUCCESS (intento 1 HTTP429 NOT_RUN, recuperado mismo SHA); surface y V2 previamente PASS mismo código de producto. Comparación de capturas reales Cocina M3, Finanzas D25 (portada/oscuro) e Inicio R3: familia reconocible, navegación/paleta consistente, pero títulos/métricas/iconografía de Cocina menos prominentes; D25 presenta título de métrica con icono lineal y valor principal prominente con ancho completo. No reabrir M1/M2 ni rediseñar.
## B2
Alinear métricas al patrón de Finanzas: encabezado icono/título y valor destacado a ancho completo, títulos de sección y filas con titleMedium compartido, iconos de 24dp desde spacing existente, borde estándar para tarjeta dense opt-in. Link de detalle con padding compacto opt-in y mínimo 48dp preservado para dar ancho a título. Icono de identidad neutral de listo para comer (no marca éxito cuando falta fuente). Conservar tres tabs, secciones, orden, estados, datos y navegación. A 200% apilar/refluir/scroll, no ocultar texto. No prometer equivalencia pixel-perfect ni que toda portada entre en viewport.
## B3
Reutilizar tokens, componentes compartidos, Material3 e iconos disponibles sin biblioteca ni fuente de verdad paralela; variante dense y compact link explícitas, defaults y estilo nativo Finanzas/Inicio congelados. No introducir banner, nuevo estado, acción ni contrato. Revisión estática de borrador contra capturas; no build local Android.
## B4
Rutas literales:
1. `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5KitchenProductSurface.kt`
2. `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ProductComponents.kt`
3. `.github/workflows/faro-v5-product-first-ux-d14-global-navigation-android.yml`
Workflow nuevo carril exact3 de la misma unidad sólo tras último B7 PASS exact2 capture fix; conserva carriles previos, diff literal, preflight, suite y 28 PNG.
## B5
Oráculos existentes sin edición: D14 7 + Cocina 6, 28 PNG, fuente 100/200, claro/oscuro, capturas distintas, APK/procedencia y offline; regresiones surface, Home, V2 según disparos. Revisar títulos, métricas, contraste/legibilidad, anillos, 48dp, estado desconocido y separaciones; comparar contra D25/D01 y referencia Premium. STOP ante cualquier rojo; recuperación infra sólo por evidencia. No cambios semánticos, permisos ni motores. D0 guardia, READY separado, único commit funcional, WAIT_CI con writer RELEASED. No M4 antes de aceptación visual y autorización nueva.
