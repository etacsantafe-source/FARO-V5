# FARO V5 — W05-A3A1C4J2 S1B0 · caracterización física del CAS legado, B1–B5

Fecha local 2026-11-29. Baseline \`1c2e2a22a2db63011337d08bf7d9c29bdc4c5e6e\`. Unidad \`S4_W05_A3A1C4J2S1B0_LEGACY_FULL_POINTER_CAS_CHARACTERIZATION_DEV\`.
**B5 GO únicamente para intentar B6 de dos rutas nuevas TEST/CI, después de guard documental SUCCESS y permiso READY exact2. B6/B7 NOT_RUN; NO se autoriza API CAS nueva, SQL16 ACTIVE ni cambiar producción.**

## B1 — evidencia específica

- \`FileActiveGenerationPointer.kt\` SHA blob \`9b101a489819297ddf70406b990e5e5952de2a7b\`: \`compareAndSet\` usa sólo \`generationId\`, aunque \`read()\` devuelve \`ActiveGenerationPointer(sequence,generationId)\`. Un origen stale N no queda protegido si el ID reaparece en N+2.
- \`FileSql16WalIntentLedger.kt\` blob \`8133a14a31cd7ab8e6291425ae688fdd8dd81862\` y C4J1 blob \`54a708b51616d2744ae121b65c0e563da8b7e74d\` usan el root \`finance9-dev-root.lock\`. El puntero legacy no lo exige; un FileLock advisory no obliga a terceros a cooperar.
- Predecesor S1A B7 PASS XML 56/56 CI46331469346, cierre SHA \`1c2e2a22a2db63011337d08bf7d9c29bdc4c5e6e\`, guard 46331755427 SUCCESS, writer RELEASED epoch2420, permit BLOCKED. S0B1C2C 58/58 y S0B1C2B 26/26 B7 PASS. No repetir suites completas ni tareas ya cerradas.
- Resultado esperado de la caracterización: evidenciar que **EL MÉTODO LEGADO ADMITE** stale ID-only y bypass del root lease incluso tras operación root protegida. Es prueba de existencia de brecha, NO una prueba de protección. Si el comportamiento real difiere, documentar resultados originales y reauditar antes de nuevos permisos.

## B2 — reutilización y V4.4

Sólo usar \`FileActiveGenerationPointer\`, \`ActiveGenerationPointer\`, \`FileChannel\` y \`FileLock\` existentes sobre \`@TempDir\`; conservar los tests de \`GenerationSwitchCoordinatorT2Test\` y \`GenerationPreSwitchAdmissionT2Test\` intactos como regresión. V4.4 es referencia UX no aplicable a CAS. No modificar \`FileActiveGenerationPointer\`, \`DurableRecordDirectory\`, \`GenerationSwitchCoordinator\`, \`ValidatedGenerationActivationCoordinator\` ni C4J1. No impactar Evidence/Reality productivos.

## B3 — alternativas y documentación

- Dummy/mock que devuelve false en stale expectedId: DESCARTAR, escondería la brecha real.
- Atribuir a \`FileLock\` un efecto que el método legacy no comprueba: DESCARTAR.
- **ADAPTAR** pruebas reales TempDir de source N → target N+1 → source N+2 → stale legacy CAS N+3 y de lock raíz ocupado por otro canal + operación legacy que lo ignora; verificar readback duradero, root lock sigue válido, y no se escribe journal real.
- Fuentes primarias: https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/FileLock.html, https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/Files.html. No nuevas dependencias, sin API paga.

## B4 — contrato exacto y rutas congeladas

1. \`v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16LegacyPointerCasCharacterizationT2Test.kt\` NUEVO: mínimo 10 casos JUnit, cada uno \`@TempDir\`, todos nombres prefijo \`s1b0\`. Reproducir ABA y root-lock advisory con \`FileActiveGenerationPointer\` original, tests de ID foráneo, no-op, secuencia/lectura duradera, canal root revocado y lock overlap JVM. No tocar directorio externo ni SQL16 real.
2. \`.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b0-cas-characterization.yml\` NUEVO: parent READY exact2 preflight, Java21/Gradle, JUnit dirigido clase nueva más regresión \`GenerationSwitchCoordinatorT2Test\` (5) y \`GenerationPreSwitchAdmissionT2Test\` (6). Contar XML ORIGINAL n + 5 + 6, cero failures/errors/skipped, casos únicos y artifact XML. Verificar guard protocolo SHA.

No alterar código \`v5/**/src/main/**\`. Si se necesita tercera ruta, reauditar y permiso nuevo. Los tests SOLO pueden cambiar puntero dentro de \`@TempDir\`. El workflow no autoriza modificar puntero de la app.

## B5 — adversarial, GO delimitado

Positivos para observación de **riesgo**: legacy CAS publica después de ABA con ID reciclado; legacy CAS publica mientras root lease genuino está ocupado; lectura de FileActiveGenerationPointer segundo objeto observa secuencia real; el lock permanece exclusivo pese a bypass. Negativos: expected ID incorrecto debe devolver null, same target prohibido, lock overlap debe fallar, lectores no cambian puntero. No tomar que estos PASS sean cierre de S1B: B7 de S1B0 certifica sólo que el comportamiento histórico está reproducido. No activar SQL16, aceptar writes, rollback, fase journal o Apply.
**B5 GO para intentar B6 únicamente de caracterización aislada exact2.** No emitir READY hasta document guard SUCCESS. S1B1/S1B2/S1C/S1D/E todavía NO-GO.
