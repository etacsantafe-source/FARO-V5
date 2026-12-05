# FARO V5 · W05-A3 / S1B1D2B0B1 — árbol de lectura preexistente DEV (B1–B5)

Fecha 2026-11-30; rama `work/s3-night-20261102`; HEAD baseline `09b7533674ff12008a7f1be04555e584f7161541`.
Unidad exacta: `S4_W05_A3A1C4J2S1B1D2B0B1_PREEXISTING_TREE_TEST_DEV`.
**B5 GO CONDICIONAL sólo para una suite JVM test-only con 3 casos nuevos y un workflow, después de guardia documental SUCCESS y permiso separado READY de 2 rutas.** No es GO para la API funcional PRE/POST, C4J1, SQL16 ACTIVE, activación productiva, CAS, nueva escritura material ni campaña G15.

## B1 — evidencia real y brecha falsable

- Checkpoint previo D2B0B `09b7533674ff12008a7f1be04555e584f7161541`, guardia `46426197161` SUCCESS. Documento de frontera `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D2B0B_TYPED_PREPOST_READONLY_FENCES_B1_B5_20261130.md` blob `828ea29cbc393b9c800cf7b1c13dfb512a9a2927`: funcional NO-GO, siguiente experimento test-only independiente.
- D2B0A B7 PASS sólo caracterizó árbol AUSENTE: 3/3 XML original en CI `46419631043`, guardia `46419631026`, código `3fa9de8b23e973053432bcee02dbc1fdfa4d10d9`. Pointer.read crea `bootstrap/active`; WAL Ledger.acquire crea `bootstrap/sql16-wal-intents`; owner D2A crea lock, no bootstrap. No repetir esos casos.
- Código real auditado: `FileActiveGenerationPointer.kt` blob `9b101a489819297ddf70406b990e5e5952de2a7b`; `DurableRecordFiles.kt` blob `608097f740bcbabf927db13bc18983e74df81c37` usa `Files.createDirectories`; `FileBootstrapJournal.kt` blob `c61a2f7d5e952006c52ff0649b981e8df7fc3bc4` crea `bootstrap/journal` en constructor; `FileStorageGenerationLayout.kt` blob `a1ebd4ce3c4a0f54284dacae1af0490ba7c73efa` crea `generations` en constructor; `FileSql16WalIntentLedger.kt` blob `8133a14a31cd7ab8e6291425ae688fdd8dd81862` inicializa pointer, layout, journal, intent directory, y abre `finance9-dev-root.lock` con `CREATE`.
- Por tanto el árbol mínimo de inicialización existente no consta sólo de 2 directorios: `bootstrap/`, `bootstrap/active/`, `bootstrap/journal/`, `bootstrap/sql16-wal-intents/`, `generations/` y `finance9-dev-root.lock`. Falta observar si inicializar apuntador + ledger cuando TODO existe evita **nuevas entradas** y mantiene identidad de entradas. No equivale a cero I/O ni a confinamiento entre procesos.
- C4J1 aún posee raw channel/lease y callback PRE legacy; owner D2A dormido no está conectado a C4J1. C4J1 permanece `VALIDATED`-only. No se puede definir la ausencia de side effects del futuro bridge como hecho actual.

## B2 — comparación V4.4 / reutilización / no repetir

V4.4 es referencia de UX, no de persistencia SQL16. Reusar `@TempDir`, `SingleProcessMaterialWriteGate`, `FileActiveGenerationPointer.read`, `FileSql16WalIntentLedger.acquire`, `Files.walk`, `BasicFileAttributes.fileKey`, `NOFOLLOW_LINKS`, y Java21/JUnit5. No duplicar owner, root lock, pruebas de D2A 5/5, D2B0A 3/3, S1B1C 5/5, D1 4/4, Household16 históricas, A1/A2 ni W1–W4. Este test no reemplaza ninguna prueba de contratos de bytes INTENT o SQL.

## B3 — investigación, opciones y decisión

- A. Suponer que `createDirectories` es inocuo si el directorio ya existe: **DESCARTAR como prueba**, estudiar ejecutando el constructor verdadero en root previamente poblado.
- B. Modificar `src/main` y añadir `readOnly=true`: **DESCARTAR**, cambia lógica sin evidencia ni permiso y no restringe callback.
- C. Usar un mock de constructor: **DESCARTAR**, no observa efectos reales.
- D. **USAR para caracterización**: árbol de prueba completo preparado antes de tomar snapshot (incluido archivo lock existente de 0 bytes); tomar snapshot de entradas relativas, tipo, tamaño y fileKey; inicializar de verdad pointer.read y WAL Ledger.acquire sin preparar INTENT; comparar árbol posterior. Excluir atime/ctime de la afirmación.
- E. **USAR como guardia de fixture, NO como API de producción**: helper privado del TEST exige por `NOFOLLOW_LINKS` directorios y archivo lock preexistentes, no symlinks, `toRealPath()==canonical`; debe rechazar un directorio faltante y un symlink antes de construir Ledger. Su éxito NO demuestra que `src/main` use el helper.
- F. Usar watcher o solo contabilizar número de entradas: **DESCARTAR** por posibles sustituciones con igual recuento.
- G. Cambiar a `openat/fstat` nativo y testing Android: **REFERENCIA FUTURA**, no forma parte de esta unidad.

Fuentes primarias: código de FARO indicado arriba y APIs oficiales Java21 `Files`, `FileChannel`, `BasicFileAttributes`, `NOFOLLOW_LINKS`. Son pruebas locales Linux/JDK21 y no garantizan exclusión de procesos adversarios, atime ni durabilidad tras crash.

## B4 — alcance congelado B6 y aceptación

Solo se permitirá crear **2 rutas NUEVAS**, nada de `src/main`, scripts, gradle, SQLite, manifest, APK o pointer:

1. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16PreexistingReadonlyTreeProbeT2Test.kt`
2. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0b1-preexisting-tree.yml`

Suite JUnit5 clase `Sql16PreexistingReadonlyTreeProbeT2Test`, `@TempDir`, exactamente TRES casos prefix `s1b1d2b0b1`:

- `s1b1d2b0b1PreexistingTreeReaderInitializersPreserveEntryIdentity`: crear antes cinco directorios (bootstrap, active, journal, intents, generations) y root.lock regular de 0 bytes. Snapshot ordenado de entradas relativas + `fileKey`, tipo y tamaño. `FileActiveGenerationPointer(root).read()` devuelve null, `FileSql16WalIntentLedger.acquire(root,gate,{true}).use { }` conserva árbol. Sin llamada prepareIntent, CAS, aplicación ni SQL real. Si añade/remueve entrada/alias falla.
- `s1b1d2b0b1MissingPreexistingIntentDirFailsTestPreflightWithoutMkdir`: árbol fixture excepto intents, helper test-only chequea estructura y lanza antes de constructor; demostrar que intents sigue ausente y no creció árbol tras fallo. No afirmar que el Ledger actual rechaza estructura faltante.
- `s1b1d2b0b1SymlinkActiveDirRejectedByTestPreflightWithoutConstructor`: crear bootstrap/active como symlink hacia un directorio en la raíz temporal; helper TEST lo rechaza sin construir lectores, sin seguir alias y con árbol inalterado. No afirmar que `FileActiveGenerationPointer` actual cumple ese rechazo.

Workflow nuevo en push sobre rutas exactas, parent READY exact2, `faro-protocol-gate.py --mode preflight --head HEAD^` y unit exacta, bloquea `src/main`, Java21 y `./gradlew :maintenance:test --tests ar.com.faro.v5.maintenance.Sql16PreexistingReadonlyTreeProbeT2Test`; validar XML ORIGINAL `(tests,failures,errors,skipped)=(3,0,0,0)`, tres nombres esperados prefix, artefacto XML original con `if: always()`. La CI verde prueba SOLO comportamientos del fixture y constructores en Linux, no safe bridge productivo.

## B5 — revisión adversarial y disposición

**GO TEST-ONLY condicional**: no crear archivo de política por un resultado aparente; no llamar `Ledger.acquire` en los dos fallos previos; ninguna fuente funcional modificada; no exponer raw FileLock; usar ids/snapshot reales en @TempDir, no afirmar ausencia de escrituras físicas absolutas. Fallar si fileKey no existe donde se exige o si faltan rutas. Guard documental GREEN antes de permiso `READY` separado exact2; guard del READY GREEN antes de B6. El B7 debe comprobar diff, code SHA, guard/CI mismo SHA, XML original/artifact y consumir el permiso.

**NO-GO** para D2B0B2 API tipada hasta diseño y pruebas adicionales del builder sin creación; C4J1, CAS, S1B2, S1C, host adversario, Android/G15, SQL16 ACTIVE, V2 productiva, pagos, stock real y Auto/Noche siguen OFF. El test-only no da autorización a mover puntero ni a tocar datos reales.

Estado al publicar B1–B5: documentación preparada; B6/B7 NOT_RUN, READY NOT_ISSUED; siguiente paso guard doc, permiso limitado, guard READY, código exact2, CI, B7.
