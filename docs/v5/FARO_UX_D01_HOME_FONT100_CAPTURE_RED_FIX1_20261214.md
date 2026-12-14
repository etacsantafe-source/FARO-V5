# D01 captura 100% · B7 RED_FIX1 / B1–B5
Unidad `S4_PRODUCT_FIRST_UX_D01_HOME_FONT100_CAPTURE_DEV`, sin cambios a APK funcional. B7 anterior D01 200% sigue certificado.
## B7
SHA 165e7d357f334a0ae1bc9ca2d81ac0eee558953f, guardia 49307674682 SUCCESS, preflight exact1. CI 49307674435 FAILURE al ejecutar H06 en clean install 100%: ComposeTimeout 60000ms en línea 140 (espera/click nav CHAT inmediatamente tras cambiar modo noche), 1 test/1 failure. Artefacto 16760804625 ZIP SHA256 253da4f9ac1d028b449278f8db287e97e3fce402e42212ca9c115f88b81122c8, integridad PASS; XML cff0c76e55f9754e44d41502092f0a8f36e96fd294697b7d016bfe156c552150; font-scale 1.0 y API35; APK build/instalado SHA 6f26eb56d6eb010e1a50c72823b26cfb51d09cb7a917a7e902f4959586e82b18. Los cuatro .png contienen datos de error cat (no PNG); no mostrar ni declarar capturas. Writer RELEASED 4086.
## B1
H06 solo cambia tema antes de esperar Workspace canónico y durante startup; posible admisión asíncrona/recreación, o IME ocultando barra en Chat; Material NavigationBar estándar a 100 usa semántica diferente a custom row 200. No afirmar causa única sin diagnóstico. Crash log vacío. 
## B2
Delta únicamente arnés H06: a 100 esperar Inicio y héroe antes del primer cambio tema, ocultar teclado real antes de gesto, buscar tag canónico merged/unmerged o rótulo único clicable, comprobar visible y foco real; conservar selección Inicio/Chat/Inicio y oráculos de prioridades y capturas originales. En fallo preservar captura diagnóstica y semántica; workflow sólo recolecta PNG magic real (no salida de error). Rama 200% del H06 y nueve casos previos quedan intactos; no alterar código de aplicación.
## B3
Reusar helper de IME ya probado D14 y semántica de NavigationBar; descartar inventar capturas o bajar umbral/parcial PASS. Test de UI real, ningún dato real.
## B4
Exact2, subconjunto de cinco rutas D01 humano original, ambas del arnés autorizado; no ruta nueva:
- `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4UXD01HomePriorityAndroidTest.kt`
- `.github/workflows/faro-v5-product-first-ux-d01-home-priority-android.yml`
Guard, READY separado, preflight, CAS; B6 pendiente. YAML/bash syntax PASS.
## B5
H06 1/1 real fuente 1.0 API35 y cuatro PNG validos; confirmación fuente, APK instalado, sin INTERNET, XML y hashes, y foco. Si continúa fallo conservar diagnóstico explícito; no tocar funcionalidad sin autorización. X09 legacy sigue pendiente corrección separada. G15, prod y Auto/Noche OFF.
