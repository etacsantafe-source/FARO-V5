# FARO V5 — S4 W05 A3A1C4J2 S1B1D2B0B1 B7 PASS scoped · árbol READ_ONLY preexistente, XML3

Fecha Argentina: 2026-11-30. Rama: `work/s3-night-20261102`.
Unidad: `S4_W05_A3A1C4J2S1B1D2B0B1_PREEXISTING_TREE_TEST_DEV`.
Código B6 `b5682a9583efd1cd082dc61c3c4f64bae2489ab6`. Parent permiso READY `72f7c6bdc3bf7fa74538728597b667df7994027a`.
**B7 PASS sólo para tres tests originales de caracterización JVM DEV. No autoriza puente PRE/POST funcional, C4J1, publicación CAS, SQL16 ACTIVE ni productivo.**

## B7 — evidencia original verificada

- B1–B5: `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D2B0B1_PREEXISTING_READ_TREE_B1_B5_20261130.md`, blob `ce78c3784abe17157265123a6a0cfe69b8f35e36`, guard documental `46426670186` SUCCESS.
- Permiso READY exact2 independiente, guard `46426846185` SUCCESS.
- Diff B6 respecto a parent: exactamente dos rutas nuevas, sin `src/main`, `docs/`, `scripts/`, SQLite, puntero, owner, journal ni dispositivo:
  1. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16PreexistingReadonlyTreeProbeT2Test.kt`
  2. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0b1-preexisting-tree.yml`
- Guardia obligatoria del código `46427097996` completed/SUCCESS en SHA `b5682a9583efd1cd082dc61c3c4f64bae2489ab6`.
- GitHub Actions CI `46427098108` completed/SUCCESS en MISMO SHA; job `141876763359` SUCCESS; preflight de parent READY exact2, Gradle `:maintenance:test --tests ar.com.faro.v5.maintenance.Sql16PreexistingReadonlyTreeProbeT2Test`, check de XML original todos SUCCESS. `BUILD SUCCESSFUL`.
- Artifact original `15381367909` llamado `faro-s1b1d2b0b1-original-xml`, ZIP descargado/abierto de forma independiente. XML exacto: `TEST-ar.com.faro.v5.maintenance.Sql16PreexistingReadonlyTreeProbeT2Test.xml`.
- SHA-256 del XML SIN comprimir `0d7958bf5c77c5a57d9f2fa46a27b7c5b980e0b59fc3dd2649c405382a117cdc`; atributos originales `tests=3, failures=0, errors=0, skipped=0`; tres `testcase` únicos sin `failure/error/skipped`:
  - `s1b1d2b0b1PreexistingTreeReaderInitializersPreserveEntryIdentity()`
  - `s1b1d2b0b1MissingPreexistingIntentDirFailsTestPreflightWithoutMkdir()`
  - `s1b1d2b0b1SymlinkActiveDirRejectedByTestPreflightWithoutConstructor()`

## B7 — lectura adversarial (límites y riesgo residual)

1. El test de árbol existente inicializa `FileActiveGenerationPointer.read()` y `FileSql16WalIntentLedger.acquire()` con directorios y lock de longitud cero ya existentes. El snapshot de nombres, fileKey, tipo y tamaño permaneció igual. Esto NO valida atime/ctime, durabilidad crash, alias concurrente, no-replace, full SQL16/WAL read, tránsito PRE/POST, Android ni proceso ajeno.
2. El preflight para directorio faltante y symlink es un **helper privado exclusivo del test**. El código productivo NO lo invoca; esos dos casos no prueban que los lectores actuales rechacen dichas estructuras antes de intentar crear.
3. Hallazgo adicional pendiente: `FileGenerationReplayFence.kt`, blob `130d05b9203f5cce9273368f38ee124aa8d9e5a2`, instancia `DurableRecordDirectory(bootstrap/replay-fences)` y el método `FileSql16WalIntentLedger.requireBacking` llama `FileGenerationReplayFence(root).isInstalled(...)`. Por tanto, la observación INTENT completa tiene otro `createDirectories` transitivo aún no caracterizado dentro de B0B1. La suite cerrada solo cubre CONSTRUCTORES pointer+ledger sobre estructura preexistente, no `observeCanonicalUnderIntent` ni `requireBacking`.
4. Owner D2A permanece dormido, C4J1 mantiene raw channel/lease y callback de PRE legacy; no hay puente tipado autorizado. `FileLock` es advisory y `closedDevHost` proviene del caller. Cinco escritores ID-only S1B2 siguen abiertos. No declarar exclusividad global ni activar SQL16.
5. El código B6 no repite D2B0A XML3 sobre árbol faltante, D2A XML5 owner, S1B1C XML5 ni D1 XML4.

## B7 — cierre acotado y siguiente unidad

**D2B0B1 B7 PASS DEV test-only XML3**: consumir `READY`, registrar `last_code_review PASS` con prueba exacta y `BLOCKED` para código posterior. Escribir puntero y liberar writer CAS remoto, ejecutar guard documental final en nuevo checkpoint; no afirmar cierre hasta verificar su éxito y writer RELEASED.

**NEXT D2B0B2 B1–B5**: auditoría READ_ONLY del recorrido `requireBacking`/replay-fences transitivos y contratos de preflight sin creación (estructura preexistente + NOFOLLOW), con investigación de API tipada PRE/POST sin raw lease ni callbacks arbitrarios. NO-GO para B6 funcional/READY hasta resolver filesystem side-effects, identidad de owner, host y separación de fases. SQL16 ACTIVE, V2 productiva, Apply, pagos, stock real, Auto/Noche y G15 OFF.
