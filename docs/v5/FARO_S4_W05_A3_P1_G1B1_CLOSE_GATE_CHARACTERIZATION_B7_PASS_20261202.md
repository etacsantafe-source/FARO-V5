# FARO V5 · P1 G1B1 — B7 PASS de caracterización

## B7 — PASS TEST_ONLY
- B6 57a66258b3926dcfe03a024eea15e319291a5db8, permiso padre 110d3e45d978b63425b1395c9c650da60bea3cc2. Exactas tres rutas de pruebas y dos rutas CI, preflight PASS; guardia del código 46817004721 SUCCESS.
- CI dirigida 46817004833 SUCCESS, artefacto original 15572704767, ZIP SHA256 fe7fbf1fa71a6eb35c26eb280dfe51777c3c1956d30e6f989567e8fb6dcba1ad, verificado al descargar y analizar. Tres XML, 6/6, cero fallas, errores y skips.
- Graph 3/3 (78a438acd6b875cddcaae0a65420f9b41307b069186554f03068e3d0cc2e8b80): cinco handles físicos Linux abiertos/cerrados; cierre doble; Reality rechaza close durante transacción mientras el cierre legacy retorna; los otros cuatro cierran; tras rollback se puede cerrar y reabrir; rechazo del verificador libera Workspace y permite nuevo intento.
- Gate 1/1 (45124467a76a93a1445b54de910a6f8c89626c15d4966e2a44c84cf5056e8e8d): READ→WRITE rechazado mediante intento temporizado sobre el lock real; WRITE→READ funciona y libera.
- DEV root 2/2 (4c810070602fdb95ff27232eaa08c2ce16b3f69add30f7bc07ea8baa0fd206c6): un proceso Linux separado queda excluido hasta cerrar la sesión; un segundo gate no puede tomar el mismo root por FileDevRootLease; el reemplazo del inode invalida liveness incluso al restituirlo.
- El rechazo de cierre de Reality es real y ocurre antes de la llamada al driver. La caracterización no cubre fallo de driver en Workspace ni cierre fallido con retención de lease en cada host. El workflow G1B0 está correctamente omitido para esta unidad, Home notices 46817004700 SUCCESS. Este B7 es de JVM Linux y no acredita API35, APK, integración de hosts, P1 global o SQL16 ACTIVE.
- Consumir permiso TEST_ONLY. Siguiente B1–B5 diferencial de primitivas en `docs/v5/FARO_S4_W05_A3_P1_G1B1_VERIFIED_CLOSE_FUNCTIONAL_DELTA_20261202.md`, sujeto a guardia y READY independiente. V2 productiva, pagos, stock real y Auto/Noche OFF.
