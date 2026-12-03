# P2 S1E — aceptación integral SQL16 DEV aislado
Unidad S4_W05_A3_P2_S1E_INTEGRAL_DEV_ACCEPTANCE. Base d9b688b857bd482161cc8f88603ab651e61cd659, guard 47157401904 SUCCESS; S1D final docs/v5/FARO_S4_W05_A3_P2_S1D_POINTER_LINK_RECONCILE_B7_20261203.md. Referencia de alcance: master S1 SQL16 ACTIVATION RECOVERY 20261129.
## B1 — evidencia y hueco
S1A política read-only B7 histórica, S1B namespace/append exacto y arranque autenticado fe48b7ee8daf8a897b963441e9318f256cccb93a, S1C observación PRE/POST 089ba97f15ff86ead96b4525ebe590cc535cc13a, S1D transición/reinicio/rollback 10db425a1c4475955b5deff3cd57b5be7a70a05c y enlace interrumpido docs/v5/FARO_S4_W05_A3_P2_S1D_POINTER_LINK_RECONCILE_B7_20261203.md. Falta repetir la aceptación integral de sus conexiones en un SHA común; no abrir rutas productivas.
## B2 — reutilización
Reusar tests nativos Material WAL y seis secciones Cocina, el archivo V13 real en los tres casos legacy de respaldo físico y el guard de siete bloques. V4.4 sólo referencia UX, sin cambio. No repetir P1 ni suites no afectadas.
## B3 — alternativas
Reusar Java FileLock/FileChannel y SQLite WAL ya auditados. ADAPTAR una matriz única dirigida con recuperación real y comprobación nativa de la copia seleccionada; DESCARTAR repetir whole suite, prometer protección ante manipulación total o activar host Android para forzar un APK. El arranque P2 implementado es offline Linux/JDK21/SDS, sin ruta Android o host expuesta; API35/APK no aplica a esta aceptación específica y G15 queda NO_RUN.
## B4 — rutas exactas test-only
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- .github/workflows/faro-v5-p2-s1e-integral-dev-acceptance.yml
Caso integrado nuevo: materializar raíz autenticada; seleccionar SQL16 por CAS; comprobar en copias de lectura cinco SQLite por generación, seis secciones Cocina, cinco recibos y una fila sólo WAL; rollback N+2 sin material writes, idempotencia al reabrir con owner nuevo y origen intacto. Repetir 17 casos exactos de bootstrap, PRE/POST, transición y enlaces (incluidos crashes reales) y tres controles positivos del sobre V13 real, INTENT y recibo físico. XML originales 21/21, no omisiones.
## B5 — GO test-only
Sólo CI por SHA, guardia y originales comprobados habilitan B7 global DEV aislado. Si no hay evidencia de los cinco, recibos, guard, ausencia de mutación o recuperación/negativas, STOP. NO GO para SQL16 productivo/ACTIVE de usuario, V2 productiva, Android/APK, Apply, pagos, stock real, Auto/Noche ni Moto G15. Tras cierre sólo dejar A3A2 preparado lectura, sin iniciar.
