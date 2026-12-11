# UX01-R1 · B7 RED_FIX diferenciado
## B7 · RED_FIX
SHA probado `70a76b5ded90b86f908f0b66b9feabe5597037b5`, [guardia 48694210451](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48694210451) SUCCESS. [CI 48694210809](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48694210809) Android API35 compiló y ejecutó los ocho casos; V01/V02/V06/V08 PASS, V03/V04/V05/V07 FAIL. [ZIP original 16479100334](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48694210809/artifacts/16479100334), SHA-256 `5a99a947d177ecd8370241cbd65b823828d99009f7b7348f23ee81a850453c71`, verificado con los resultados originales y las cuatro capturas reales asociadas. No se certifica cierre.
- V03 confundió el botón de creación con títulos Workspace idénticos: identificar el botón por su descripción real. Dar estado accesible de selección a las filas ProductFirst, sin alterar títulos, orden ni identidad.
- V04/V05 dependían de que siguiera seleccionado el chat sembrado por V01. Sembrar/verificar el mensaje real dentro de cada caso. V04 verificará el retorno real, foco sin robo al abrir búsqueda, resultados y limpieza; V05 retiene el IME visible y Enviar.
- V07 no distinguía cuál entrada reciente con el mismo título era la activa. Usar la semántica de selección, exigir el mismo ID canónico y la misma cantidad, y preparar un borrador real del propio caso si falta. V06 mantiene prueba de ausencia de autoguardado y el relanzamiento frío del workflow deberá comprobar el borrador.
- Lectura visual de las capturas: bajar prominencia y longitud de la acción local y dar márgenes al compositor a 200%; conservar etiqueta accesible completa. Mantener Row legado sin opt-in en los controles locales.
## B1 · Conservado
Diferencial visual y referencias base sin cambios: `docs/v5/FARO_UX01_R1_VISUAL_ADAPTIVE_B1_B5_20261210.md`. Se conservan el B6 y los originales rojos, no hay cambio a datos ni a la selección canónica.
## B2 · Diferencial
Sólo presentación accesible ProductFirst y datos de prueba por caso. Navegación, callbacks, ruta de localización y catálogo de operaciones intactos.
## B3 · Alternativas
Usar semántica Compose de selección ya disponible, no agregar rutas, títulos artificiales ni IDs privados a la interfaz. No bajar criterios, fuente o API.
## B4 · Subconjunto exacto RED_FIX
- `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ShellNavigation.kt`
- `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ActiveChatTimeline.kt`
- `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5TextComposer.kt`
- `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4UX01R1VisualAndroidTest.kt`
## B5 · Preauditoría
Mantener V01–V08 y repetir en el SHA corregido porque cambian superficies visuales compartidas, selección accesible y preparación de fixtures. Comprobar alcance, mismos XML y cuatro capturas finales, misma política DEV y relanzamiento. STOP a novena ruta, mutaciones fuera de pruebas, IA/Apply, permisos, G15 y W11.
