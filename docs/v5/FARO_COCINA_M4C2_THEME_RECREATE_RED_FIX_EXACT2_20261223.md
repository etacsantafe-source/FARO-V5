# M4C2 · RED_FIX2 cambio de tema y recreación exact2 — NO READY
22/12/2026 ART. HEAD 843c0d7d2d4aed0659d35dac581989d738d0e4dd; guardia 51213094305 SUCCESS, writer RELEASED 4555. Fuente corregida 99b9247b81ce0740def4d30ea452e07eb910937f; CI 51212970086, tres jobs Android, uno rojo. No repetir mismo SHA ni declarar verde por 200%.

## B1
Artefactos originales descargados y hashes verificados: 17613497591 2b5e32c4b7f73e262a0ace6c0573d35315fd5f8241eadb6bb4d8dcf4b3846b3e (111 JVM PASS); 17614160936 9f97207d7017e596d753ce240613c9a7d282d9dab9ca265862bf84f4eda7a6ba (h00 1/1 PASS); 17613209806 83890fe71184be65e7f9d409792b1787c28d24f9b34cf89d2ddbd0d7f482bf82 (h01 h02 h03 200%, 3/3 PASS, cuatro PNG); 17612823164 9a7343a5db7711f99eba718dd448ede660e30ae46f7f1cd1105f3a6985d01f5e (100%, h02/h03 PASS, h01 FAIL; menu/denied PNG, no dark/light). De siete fallos originales, seis resueltos; conserva 12 Android anteriores no afectados de CI 51207570377 y 111 JVM nuevos (no sumar los 111 duplicados). Resultado acumulado 129/130 cubiertos, 1 pendiente. Logs job 158190476136, timeout h01 línea 272 → openKitchen línea 64 (d14-navigation), antes de navegar a Cocina y sin siquiera emitir una consulta. Distinto del primer fallo de montaje SMART_COMPRA línea 204, corregido.

## B2/B3 (diferencial)
h01 cambia cmd uimode night, espera configuración y foco, y llama de inmediato openKitchen, pero no recrea explícitamente Activity después de cambio de tema. M4C1 s01 certificado sí usa barrera native focus → scenario.recreate() → barrera foco → assert configuración y navegación en la nueva Activity. Reutilizar ese patrón ya probado, no más timeout ni modificación de producto. Hipótesis verificada por diferencial de test y punto de fallo: carrera en startup/navegación tras cambio de configuración. No afirmar causalidad de infraestructura demostrada: si recreación vuelve a fallar, STOP con evidencia antes de tocar app. Capturar screenshot y semántica/foco en ese punto antes del teardown. No reescribir revisión, READ/MENU, permisos ni oráculos.

## B4
Exact2 subconjunto de autorización humana M4C2 exact7:
- `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4KitchenM4C2SmartCompraAndroidTest.kt`
- `.github/workflows/faro-v5-product-first-cocina-m4c2-smartcompra-android.yml`
Workflow recuperación sólo positive APK/test pair en runner aislado, 100% únicamente h01, dos PNG tema dark/light, XML exacto sin omitir ni repetir JVM (111 PASS en SHA previo) ni read-only/handoff 200 ni h02/h03. Nuevo SHA con test/CI exclusivamente; conservar árbol de app funcional y verificador provenance. No fake PASS ni suprimir rojos originales. Usar pipeline existente, no nuevo mecanismo.

## B5
Recrear tras cada cambio de tema, verificar escala/config y foco antes del gesto, conservar aserciones h01 de entrada contextual, consulta independiente, cantidad/previsión, revocación, navegación directa sin contexto, root unchanged y final recreate. Si falta D14 capturar antes de fallar y mantener timeout; no bypass de permisos ni fake test. CI exacto h01 100 con oráculos no debilitados, identidad APK app/test y dos PNG; si PASS, auditar evidencia de las otras 129 y guardia. Finanzas/Inicio y producción OFF, no G15/Auto/Noche/Work. B7 pendiente.

## B7 — RED_FIX
M4C2 fuente 99b9247b81ce0740def4d30ea452e07eb910937f: RED_FIX exact2 mismo alcance; un fallo restante de h01 entorno/configuración aún no resuelto. Danse por verificados seis casos antes fallidos con evidencia original nueva, no cierre. Guard D0, READY separado, guard, preflight, B6, CI y B7.
