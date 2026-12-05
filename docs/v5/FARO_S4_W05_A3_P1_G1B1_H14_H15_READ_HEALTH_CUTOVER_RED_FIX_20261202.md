# FARO V5 · H14/H15 cutovers DEV · RED_FIX
## B7 — RED_FIX sólo aserción contractual
B6 `59c8c03a34085d870fd2c15fb6ef1535d75018bd`, guardia 47010852015 SUCCESS; CI 47010852366 FAILURE. ZIP original `15675180853` `sha256:eb4c093ce6d9c8c9c5b1531c7d6f78d1c6417a78bace7c1cf9b9705d73d8397e` descargado y verificado. H14 7/7 XML `de52a6d587270914d21e86b6994eb8f5c6e384e7b621f1073e89418cfda9c63a`, H15 14/15 XML `0dfbf539b41d85c8004285e3d11ac4bf33920820a13965cb930c47d71a340da0`. Única falla: `exclusiveRootLeaseAndRealCompletedSelectionGateDevReader()` esperaba OverlappingFileLockException crudo; el nuevo owner lo traduce a IllegalStateException con la causa exacta. Se denegó la competencia; no hubo segunda adquisición.
## B1 — evidencia
Job 143928002634 y XML reproducen exclusivamente un cambio de envoltorio de excepción. No hay callers no-test del acquire H14/H15 que dependan del throwable específico; conservar el rechazo, causa y las condiciones de prueba.
## B2 — reutilización
Usar el contrato acotado de los openers DEV ya verificados (IllegalStateException con causa de overlap). V4.4 no aporta equivalente.
## B3 — alternativa mínima
Actualizar sólo esa aserción para comprobar tipo externo y causa exacta. No debilitar la negativa ni cambiar producción; dejar las 21 pruebas originales no afectadas y reejecutar sólo ese método.
## B4 — dos rutas y aceptación
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household15Evidence2DevJournaledCutoverTest.kt`
- `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-h14-h15-cutover-lease.yml`
CI Java21 preflight exact2, 1/1 original del método afectado y 0 fallos/errores/skips. Registrar ambos SHAs y evidencias para 22/22.
## B5 — GO condicional RED_FIX
Mismo unit_id, guardia documental y READY exact2. No habilita otros cutovers ni G1B/P1. Sin cambios en Kotlin de producto ni activaciones.
