# Inicio D01/D10/D12 · B7 RED_FIX1 y B1–B5 diferencial
Unidad `S4_PRODUCT_FIRST_UX_D01_HOME_PRIORITY_DEV`. DEV únicamente. **RED_FIX; no PASS global.**

## B7 — evidencia original del SHA 9cbc7038b90f73c119605a46219fa92371ccf017
- CI 49282658667 FAILURE, guardia 49282658552 SUCCESS, build exacta y preflight exact5 SUCCESS. Writer RELEASED 4076. ZIP original [16749916869](https://github.com/etacsantafe-source/FARO-V5/actions/runs/49282658667/artifacts/16749916869), SHA256 b30c4393bb081b1657d5d0301991fd54b764f9cd693bb6acb65fc2dbbb421, integridad PASS; XML original `ee6840356942e8ee333714a9799da43092526d9f35577c859d12982bfdbeb261`. 8/9 casos PASS: H01,H02,H03,H04,H06,N02,N03,N05. H05 FAILURE en línea 124 `assertFalse(result.hasVisualOverflow)`: texto completo y lineCount=1 superados, pero layout detectó overflow. No se omite la comprobación. API35, fuente 2.0, SHA fuente exacto, APK `c54d3351f7d820cbebbd1014e2e9a64b367407e160493faba34753392ab52231`, 4 PNG originales. El step de verificación final no se ejecutó por RED. Captura `home-dark.png` muestra los cuatro rótulos en una línea (incluido Finanzas), no prueba ausencia de overflow. No declarar paridad visual.
- Regresiones de shared path: S3 navegación 49282658441, Home notice 49282658342, Activity 49282658437, Guardados exact source 49282658583, X03 49282658521, X09 49282658418 y V2 M1/M2 49282658625 SUCCESS. W05-A2D1B 49282658719 falla preflight de otra unidad antes de build (conocido trigger histórico). S3 Guardados review 49282658485 falla en configuración de `:spec-build-logic` por artefactos Kotlin 2.4.10 faltantes en repositorios Plugin Portal/Maven; no ejecutó la suite. No atribuir a código ni afirmar PASS; no tocar fuera de alcance.

## B1 — diagnóstico diferencial
H05 `TextLayoutResult` obtiene layout auténtico. `FaroV5LargeTextNavigationItem` utiliza peso mayor para Finanzas pero dentro de `NavigationBar`, cuyo contenedor Material3 limita alturas/espaciado. El test detecta overflow aun con un renglón. Hipótesis técnica: restricciones de altura y/o ancho residual del contenedor; se prueba con nueva composición sin altura fija y diagnóstico width/height. La captura es compatible con un corte subpíxel o métricas verticales; no demuestra cuál dimensión. Otros casos y motivos de acceso pasan: preservar HomeIndicators, RadarPanels, data/focus/owner checks.

## B2 — delta
En fontScale >=1.8 y ancho compacto (<420dp), usar Surface + Row con `navigationBarsPadding`, `selectableGroup`, pesos y altura por contenido; sin imponer altura fija, sin reducir fuente, sin ocultar rótulos, conservando 4 acciones y destinos, iconos, selección, 48dp, hide IME/drawer. Resto conserva NavigationBar standard. Añadir diagnóstico H05 de `didOverflowWidth`, `didOverflowHeight`, layout size y constraints cuando falla; mantener `lineCount==1`, texto completo, no visual overflow, targets, orden y pruebas restantes. Reejecutar nueve casos por delta en shell. No modificar Home ni Radar.

## B3 — alternativa proporcionada
USAR Material Surface/Row y `Modifier.selectableGroup`/Column ya empleados, respetar insets y preferencias de fuente según documentación primaria Android Developers [accessibility](https://developer.android.com/develop/ui/compose/accessibility) y [navigation bar](https://developer.android.com/develop/ui/compose/components/navigation-bar). DESCARTAR disminuir tamaño de letra, ignorar el assert o recortar el rótulo. Sin nuevas dependencias, owner ni rutas.

## B4 — exact3 subconjunto de las cinco rutas humanas vigentes
- `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ShellNavigation.kt`
- `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4UXD01HomePriorityAndroidTest.kt`
- `.github/workflows/faro-v5-product-first-ux-d01-home-priority-android.yml`
Workflow verifica exactamente diff autorizado del padre en redfix (exact3, dentro de exact5); conserva todos los casos, assets sintéticos, XML y PNG. No tocar HomeIndicators, RadarPanels ni otras rutas. B6 NOT_RUN; READY tras guardia documental.

## B5 — aceptación
H05 360dp, API35, 200% + no overflow real, una línea completa, cuatro zonas usables y ordenadas. H01-H04/H06 y N02/N03/N05 sin regresión. Misma autoridad, navegación, revocación y revisión; no leer datos reales ni bajar fuente. 9/9 original XML, captura y hash APK/instalado, guardia exacta; guardia documental, READY separado y CAS único liberado antes de CI. STOP si no se puede resolver dentro de 3 rutas, jamás maquillar PASS. Producción, G15, W11 y Auto/Noche OFF.
