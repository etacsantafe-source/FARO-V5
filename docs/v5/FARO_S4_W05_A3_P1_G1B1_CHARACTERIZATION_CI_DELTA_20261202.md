# FARO V5 · P1 G1B1 — delta de CI para caracterización TEST_ONLY

Base 63a9f9e7f1c0364f4fc423eeecd89ad220026672. Reutiliza `FARO_S4_W05_A3_P1_G1B1_LIVE_GRAPH_CLOSE_GATE_PRECOOK_B1_B5_20261202.md` y su GO TEST_ONLY de tres rutas. Guardia de ese READY 46815723506 SUCCESS. Este delta añade únicamente dos rutas de CI. El código de producción sigue fuera de alcance.

## B1 — Evidencia
El workflow `.github/workflows/faro-v5-s4-w05-a3-p1-g1b0-coredev-root-lease.yml` se dispara al modificar el test de root lease y exige el diff histórico exacto y el marcador de G1B0. No puede ejecutar la caracterización G1B1. La CI V2 core también se activa, pero selecciona la clase histórica de generación con conteo fijo de 17 y no selecciona las tres clases de la caracterización ni publica sus XML.

## B2 — Reutilización
Reutilizar el filtro de job por FARO-UNIT de la CI SQL16 observer, JDK21, preparación Android SDK para el build host y validación/subida de resultados JUnit originales. Mantener los tests históricos, su selección y su conteo.

## B3 — Alternativas
No ejecutar B6 bajo el READY exact3 esperando que una CI de otra unidad produzca evidencia. Crear workflow dirigido y limitar el job histórico a su propio marcador. Conservar los tests históricos con clases separadas dentro de las tres rutas ya preauditadas para que los filtros históricos sigan seleccionando sus suites originales.

## B4 — Alcance y aceptación
Al alcance exact3 existente se añaden `.github/workflows/faro-v5-s4-w05-a3-p1-g1b0-coredev-root-lease.yml` (condición de job, sin alterar sus validaciones) y `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-close-gate-characterization.yml` (CI dirigida con preflight del padre, selección de las tres clases nuevas y artefacto de XML originales). Preservar la guardia global. Caracterizar el rechazo real de cierre de Reality durante una transacción vacía, cierres físicos por Linux procfs, limpieza de Workspace tras rechazo del verificador, exclusión y liveness de lease y orden READ/WRITE con operación de lock acotada.

## B5 — Disposición
GO TEST_ONLY exact5 tras guardia documental SUCCESS y READY independiente. El workflow viejo debe omitir el job para otra unidad y mantener sus validaciones cuando se ejecuta para G1B0. No se acepta XML faltante, skip de casos, sustitución de SQLite por mocks ni afirmación de cobertura para un fallo físico no inyectado. La solución funcional y hosts conservan NO-GO hasta B7 y su propio diferencial.
