# FARO V5 · W05 A3 / S1B1D2B0B2 — Auditoría de frontera PRE/POST READ_ONLY (B1–B5)

Fecha 2026-11-30; rama work/s3-night-20261102; baseline HEAD `3ecbec80e88c7d0bffd221ce53787143f6d5ef4c`.
Unidad documental `S4_W05_A3A1C4J2S1B1D2B0B2_FULL_READONLY_FENCE_PREAUDIT`.
**B5 NO-GO para nueva API funcional, C4J1, CAS, SQL16 ACTIVE y permiso READY funcional.** B1–B5 documental terminado; tests B2A se preauditan por separado.

## B1 — evidencia y ruta real

- B0B1 B7 PASS sólo JVM test-only inicializadores en árbol PREEXISTENTE; código `b5682a9583efd1cd082dc61c3c4f64bae2489ab6`, CI `46427098108` XML3/3, guard código `46427097996` SUCCESS, cierre `46427839724` SUCCESS. Evidencia `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D2B0B1_B7_PASS_PREEXISTING_READ_TREE_XML3_20261130.md`, blob `35ec90effac61d0501e44d7c33658a5b702caf3a`. No repetir.
- `FileSql16WalIntentLedger.kt` blob `8133a14a31cd7ab8e6291425ae688fdd8dd81862`: constructor inicializa `FileActiveGenerationPointer` (bootstrap/active), `FileStorageGenerationLayout` (generations), `FileBootstrapJournal` (bootstrap/journal) y `DurableRecordDirectory` (bootstrap/sql16-wal-intents). Todos usan `Files.createDirectories` transitivamente. `acquire()` usa `FileChannel.open(... CREATE, WRITE)` para finance9-dev-root.lock. B0B1 sólo certifica estabilidad de ENTRADAS de ese árbol ya existente.
- `observeCanonicalUnderIntent` (aprox. líneas 127–154) exige INTENT, llama `requireBacking` (172–215) ANTES del callback y luego de forma repetida a través del fence. `requireBacking` valida puntero full SQL15, ticket de operación, formato/stage, journal `VALIDATED`, previous `COMPLETED`, `FileGenerationReplayFence(root).isInstalled(RESTORE, ticket.target)`, hashes 5 stores y puntero/ticket originales. Un fallo anterior al replay fence NO permite inferir ausencia de mkdir si posteriormente se avanza.
- `FileGenerationReplayFence.kt` blob `130d05b9203f5cce9273368f38ee124aa8d9e5a2` crea `DurableRecordDirectory(root/bootstrap/replay-fences)` EN CONSTRUCTOR; `isInstalled` sólo lee después, pero un replay-fences ausente puede crearse. `DurableRecordFiles.kt` blob `608097f740bcbabf927db13bc18983e74df81c37` sigue sólo symlink en directorio FINAL, no el padre `bootstrap`, de modo que la política sobre alias ancestral necesita prueba adversarial propia.
- `FaroV5Household16Evidence2DevJournaledCutover.kt` blob `54a708b51616d2744ae121b65c0e563da8b7e74d` conserva `channel/lease` crudos, la API PRE por callback prestado y POST; está VALIDATED-only. Owner dormido `FileSql16DevRootLeaseOwner.kt` blob `060a5c55af8b9921c4ab98bb2ce3bdf3234ee2d4` tiene `assertFilesystemLeaseLiveDevOnly`, no publicador ni API de PRE/POST autenticada. Dos dueños incompatibles no deben coexistir.

Condición para prometer READ_ONLY estructural: todos los ancestros/directorios/locks y registros relevantes existen previamente, son canónicos (NOFOLLOW + fileKey/nlink cuando aplican), el código REAL hace preflight antes de cualquier constructor con CREATE/mkdir, y hay huella PRE/POST sin cambio. No confundir esto con garantía absoluta de cero atime ni exclusión global.

## B2 — comparación con V4.4 y reutilización sin duplicación

V4.4 informa la UX; no tiene SQL16 root owner ni equivalente a no-replace CAS. Reutilizar clases y contratos tipados existentes sin extraer raw FileLock ni duplicar el ledger/ticket. No repetir D2A XML5, D1 XML4, B1C XML5, B0A XML3, B0B1 XML3, S0B1C2B/C, W1–W4 ni A1/A2. El siguiente delta es exclusivamente replay-fences, no otra suite completa de init.

## B3 — investigación de opciones y consecuencias

1. Usar `FileGenerationReplayFence.isInstalled` como API readonly sin preflight: **DESCARTAR**, constructor crea carpeta faltante.
2. Agregar `readOnly=true` / usar callback que promete no escribir: **DESCARTAR**, no impide efectos transitivos ni suplantación de autoridad.
3. Ruta Java NIO filesystem `Files.createDirectories` + `isSymbolicLink(final)`: **INSUFICIENTE** si un ancestro contiene symlink. Requiere caracterización test-only y posteriormente preflight real.
4. Nuevo inspector tipado sin CREATE ni `DurableRecordDirectory` en el camino, con lectura de codecs ya existentes y ticket/puntero full: **INVESTIGAR** por riesgo de duplicación/inconsistencia; no entregar ninguna credencial de mutación.
5. Constructor alternativo / mode `OPEN_EXISTING_NO_CREATE` en helper de persistencia con tests adversariales de todos los ancestros: **CANDIDATO** para contrato futuro, pero migración de llamadas y retrofit C4J1 requieren B1–B5 separados, ci y permiso.
6. Un único owner Maintenance con PRE/POST tipados y API de observación sin callbacks genéricos, sin raw lease, scope expirado al salir: **DIRECCIÓN PREFERIDA**, dependiente de D2B1 y no autorizada ahora.
7. `openat`/`fstat` para garantía descriptor/inode: **REFERENCIA FUTURA**; JDK/Linux test no demuestra Android. El root lock FileLock es advisory.

Referencias de Java 21: APIs `Files`, `LinkOption.NOFOLLOW_LINKS`, `BasicFileAttributes.fileKey`, `FileLock`; la evidencia principal es código real de FARO auditado en HEAD.

## B4 — cierre por fases y aceptación binaria

- **D2B0B2A (próxima)**: test-only JUnit bajo `@TempDir` de `FileGenerationReplayFence.isInstalled`: (a) crea replay-fences ausente pese a consulta, (b) estabiliza entradas de replay-fences preexistente, (c) caracterizar symlink en el *ancestro* bootstrap y su posible atravesamiento; archivo de test + workflow nuevos, Java21, sin src/main, no manipular datos reales. B1–B5 propio, guard documental y permiso exact2.
- **D2B0B2B**: recién tras B2A B7, diseñar preflight real de árbol completo (incluye replay-fences) que falle antes del constructor, lectura tipada sin CREATE ni callback suplantable, prueba de operación/ticket/source/target/sequence y capacidad que expira. B1–B5 nuevo antes de tocar src/main; no habilitarlo por un PASS observacional.
- **D2B1**: migrar C4J1 al mismo owner Maintenance y eliminar raw lease de frontera previa sin reentrancia, conservando VALIDATED-only. **D2B2/S1B2/S1C**: identidad host/descriptor, crash recovery, cinco CAS legacy ID-only, fases; no mezclar.

## B5 — adversarial, NO-GO funcional

Bloqueos: replay-fences mkdir en operación nominalmente de lectura, padres con aliases, path-to-descriptor/TOCTOU, dueño root DEV dormido no integrado, callback PRE legacy, host closedDevHost falsificable, FileLock advisory, no-replace/CAS exacto no probado, cinco rutas ID-only, Android/G15 sin validar. Un B7 verde sobre test observacional sólo certifica la observación, no elimina el bloqueo. B6/B7 funcional NOT_RUN; READY funcional NO.

V2 productiva, SQL16 ACTIVE, Apply/pagos/stock real, Auto/Noche y G15 OFF. No cambiar main ni V4.4.
