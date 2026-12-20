# Cocina Premium M3 — RED_FIX exact2 de capturas, no código de producto
20/12/2026 local. Unidad existente S4_PRODUCT_FIRST_COCINA_PREMIUM_M3_DEV; subconjunto de autorización exact7 original. Base 119fc76fd1f7b0dca618061cd92f3d5499fe9a10, guardias 50677416089 y 50677422542 SUCCESS, writer RELEASED 4411, permiso BLOCKED.
## B7
CI 50677416136 FAILURE exclusivamente en verificador de capturas Cocina, después de build y ejecución Android SUCCESS. Original ZIP 17386479029 SHA256 f8f61a448ae04abde22f9283c6b70ae92d1e1a26218b2bb0074d5682e171520e coincide al descargar; XML originales D14 7/7, Cocina 100% 3/3, 200% 3/3, cero failures/errors/skipped. SHA fuente be4efdfff92830a7bb20e66373ed994d9ae64aef; APK/instalado en tres carriles cfcbd5add820e86a9a6f0799e99e3d07584d11fd12b557336f89e4285589fc4b. API35 offline, 28 PNG válidos 1080x2340, D14 hashes 4/4; Cocina 24 archivos pero 22 hashes distintos. Duplicados 100% overview-dark y overview-storage-dark: 974d3cf20fa9e879de6228bb998adeefc44162f9016496586681811d13d797c6; overview-light y overview-storage-light: 68df1f826f87f2b513eaf7b8a0ba2938a8d9a6eac44aa087c37d407d62cde9eb. Log falla assert len(digests)==24. No falla funcional ni externa. Regresiones Home 50677416117, surface 50677416119, V2 50677416103 SUCCESS. Visual: mejora de densidad, métricas horizontales, badges, anillos con porcentajes y tono de atención; 100% sigue requiriendo scroll para almacenamiento/abastecimiento; 200% dark storage capturó Atención, no evidencia correcta de sección. No declarar M3 visual cerrado.
## B1
Captura de tarjeta padre parcialmente visible no garantiza que sus contenidos se hayan desplazado ni que el compositor haya presentado el frame. Duplicados verificados; no atribuir de forma concluyente a una carrera de render. Usar nodos de contenido reales y barrera de frame, no cambiar app.
## B2
En k02 desplazarse hasta texto Despensa y 5 productos, assertIsDisplayed previo a cada captura. Captura tras idle Compose y dos callbacks de frame Android, sin sleeps ni aumento de timeout funcional; fallo explícito si no llega el frame. Mantener las 28 PNG y todas las aserciones, incluidos 24 hashes Cocina distintos. Escribir manifiesto antes de verificar unicidad y listar nombres duplicados en error.
## B3
Reutilizar instrumentación y Choreographer Android disponible, sin dependencia nueva, sin alterar datos, estilos, permisos, fixture, semántica o startup. No relajar oráculo ni descartar evidencia roja.
## B4
Rutas exactas:
1. `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4KitchenM3ProductAndroidTest.kt`
2. `.github/workflows/faro-v5-product-first-ux-d14-global-navigation-android.yml`
Carril existente fixtureExact para RED_FIX admite ambas. No alterar otros carriles, triggers, build o pruebas.
## B5
Verificar 13/13 pruebas, 28 capturas originales distintas dentro de sus suites, SHA APK/instalado, temas 100/200, modo offline; inspección visual del contenido real. Mantener D25/Inicio congelados, no M4/producción. STOP si vuelve a fallar. D0 con B7 RED_FIX, guardia, READY separado, B6 exact2, checkpoint WAIT_CI y writer RELEASED.
