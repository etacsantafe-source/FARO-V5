# FARO V5 — S1B1D2B0A B1–B5 constructor READ_ONLY observable

2026-11-30. HEAD baseline e84c8f8f4ff2a1619904b90a80be7d6096289f19, rama work/s3-night-20261102. Unidad S4_W05_A3A1C4J2S1B1D2B0A_READONLY_INITIALIZER_EFFECTS_TEST_DEV.
**B5 GO limitado sólo a B6 TEST-ONLY, tras guard y permiso READY exact2**; S1B1D2B0 bridge sigue NO-GO.

## B1 — evidencia / aceptación

D2B0 documental en docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D2B0_READONLY_BOUNDARY_B1_B5_20261130.md. FileActiveGenerationPointer.kt blob 9b101a489819297ddf70406b990e5e5952de2a7b crea DurableRecordDirectory(root/bootstrap/active) en su inicialización y la llamada read() observa la última versión. DurableRecordFiles.kt blob 608097f740bcbabf927db13bc18983e74df81c37 declara init Files.createDirectories. FileSql16WalIntentLedger.kt blob 8133a14a31cd7ab8e6291425ae688fdd8dd81862 declara records = DurableRecordDirectory(root/bootstrap/sql16-wal-intents), además del pointer, journal y layout. FileSql16DevRootLeaseOwner.kt blob 060a5c55af8b9921c4ab98bb2ce3bdf3234ee2d4 sólo abre file root.lock bajo una root existente. El test distingue semántica READ_ONLY de su constructor. Nada publica ni inspecciona registros reales.

## B2 — no repetir V4.4 ni suites certificadas

V4.4 no implementa los constructores durables V5. No reejecutar S1B1C XML5 de ATOMIC_MOVE, S1B1D1 XML4 de lease collage, D2A XML5 de exclusiva/inode, S0B1C2B PRE fixtures ni W1–W4. Estos tres tests nuevos observan **solo mkdir estructural** en una raíz temporal y así aportan evidencia nueva para D2B0B.

## B3 — opciones y fuentes

Fuente primaria Java21 Files.createDirectories (https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/Files.html) permite crear directorios intermedios. Fuente primaria FARO: DurableRecordDirectory.init. A: hacer mock de constructor, DESCARTAR; B: asumir readonly por nombre de método, DESCARTAR; C: JUnit5 @TempDir en CI Linux con comparación before/after, USAR; D: refactorizar src/main para evitar side-effect antes de test, DESCARTAR por falta de permiso.

## B4 — rutas exactas y tres tests

Sólo **dos nuevas rutas** para futuro B6:
1. v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16ReadonlyConstructorEffectsProbeT2Test.kt
2. .github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0a-readonly-init.yml

Nueva clase Sql16ReadonlyConstructorEffectsProbeT2Test con TRES tests prefix s1b1d2b0a:
- s1b1d2b0aInitialPointerReadCreatesMissingBootstrapActiveDirectory: Fresh @TempDir, assert !exists(root/bootstrap/active), FileActiveGenerationPointer(root).read()==null, ahora directorio creado y vacío; test PASS es observación de side effect, NO autorización de escritura.
- s1b1d2b0aWalIntentOwnerAcquisitionCreatesMissingIntentDirectory: Fresh @TempDir, root Files.isDirectory, FileSql16WalIntentLedger.acquire(root,gate,{true}).use{ assert new path bootstrap/sql16-wal-intents is directory and has zero entries }; sólo root lock y bootstrap estructural, no prepareIntent ni stage.
- s1b1d2b0aDormantRootOwnerDoesNotCreateBootstrapDirectory: Fresh @TempDir, FileSql16DevRootLeaseOwner.acquire(root,gate,{true}).use { assertFilesystemLeaseLiveDevOnly(); assert !exists(root/bootstrap); assert root/finance9-dev-root.lock regular and 0 bytes }. Esto caracteriza menor superficie del owner.

Workflow Ubuntu JDK21, preflight parent READY exact2, diff exact2, ONLY :maintenance:test --tests ar.com.faro.v5.maintenance.Sql16ReadonlyConstructorEffectsProbeT2Test; JUnit XML original exactly 3, errors/failures/skipped 0, names prefix s1b1d2b0a; artifact if:always. NO src/main, no Android install, no API paga. Guard obligatorio por commit.

## B5 — revisión adversarial

**GO test-only únicamente**, que salga PASS no significa que una inicialización que crea dirs sea segura para futuro readonly. ROOT_OWNER por sí solo crea finance9-dev-root.lock, por lo que es incorrecto describir su acquire como completamente sin escrituras. La diferencia a demostrar es sólo ausencia de bootstrap. No usar mocks, no SKIP/assumptions para que un proveedor incompatible aparezca PASS. En fallos fail-closed y RED_FIX de la misma unidad; no consumir READY hasta B7. No heredar READY de D2A ni D2B. Bridge funcional, C4J1, SQL16 ACTIVE, Productive V2, Apply, pagos, stock real, Auto/Noche OFF.

B1–B5 completos como **preparación test-only**, B6/B7 NOT_RUN. NEXT guard doc -> permiso READY exact2 -> guard READY -> B6 Linux XML3 -> B7 caracterización.
