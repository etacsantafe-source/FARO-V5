# FARO V5 — W05-A3 / S1B1D2B0B2A · B7 PASS TEST-ONLY, XML3 y hallazgo de alias ancestral

2026-11-30 Argentina. Rama `work/s3-night-20261102`. Unidad `S4_W05_A3A1C4J2S1B1D2B0B2A_REPLAY_FENCE_PATH_EFFECTS_TEST_DEV`.
B6 código `8d637e7043b328495334f8e97352cada4d795620`; padre READY `7ff4f34bdadae618db3f64f07a638f7177ae9ed1`.
**B7 PASS acotado: tres pruebas de CARACTERIZACIÓN DEV completadas. El PASS NO ES aprobación de seguridad ni del bridge funcional.** La CI confirmó una vulnerabilidad de recorrido de symlink ancestral y mkdir en una consulta.

## B7 — evidencia verificable por SHA, CI y XML

- B1–B5 `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D2B0B2A_REPLAY_FENCE_PATH_EFFECTS_B1_B5_20261130.md`, blob verificable del parent; guard documental `46428572551` SUCCESS. Permiso `READY` exact2 en parent, guard `46428754494` SUCCESS.
- Diff B6 exact2, sin fuente `src/main`, SQLite, journal, puntero, código app, host, Android ni datos reales: `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16ReplayFencePathEffectsT2Test.kt` y `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0b2a-replay-path-effects.yml`.
- Guardia obligatoria de código `46428963176` completed/SUCCESS, SHA `8d637e7043b328495334f8e97352cada4d795620`.
- CI Actions `46428962350` completed/SUCCESS, mismo SHA, job `141883264881` SUCCESS. Java21 `:maintenance:test --tests ar.com.faro.v5.maintenance.Sql16ReplayFencePathEffectsT2Test`; preflight READY exact2 y verificación XML original SUCCESS.
- Artefacto ORIGINAL `15382582852`, `faro-s1b1d2b0b2a-original-xml`, ZIP descargado y XML independiente inspeccionado. Único miembro `TEST-ar.com.faro.v5.maintenance.Sql16ReplayFencePathEffectsT2Test.xml`; SHA256 de XML sin comprimir `1fbb2917b4bdf6a9968f8be1baa27e8e80713fac88ff0958cdb3387348b8b64d`; tests=3, failures=0, errors=0, skipped=0. Tres testcases originales sin error/failure/skipped:
  1. `s1b1d2b0b2aMissingReplayFenceDirectoryCreatedByRead()` — al consultar `isInstalled` sin registro crea `bootstrap/replay-fences` vacío.
  2. `s1b1d2b0b2aPreexistingReplayFenceTreeKeepsIdentityOnRead()` — con carpeta real preexistente mantiene nombre, tipo, tamaño y fileKey de entradas (no afirma ausencia de atime/ctime).
  3. `s1b1d2b0b2aSymlinkBootstrapAncestorTraversedByRead()` — el directorio `bootstrap` simbólico a una carpeta @TempDir fue atravesado y se creó `alias-target/replay-fences`, ya que el chequeo del helper rechaza enlaces sólo del directorio final. Marcador original `S1B1D2B0B2A_BOOTSTRAP_ANCESTOR_ALIAS_TRAVERSED_UNSAFE_DEV`.

## B7 — impacto y límites

1. El tercer test **PASÓ demostrando un defecto real de confinamiento de rutas**, no una propiedad segura. `FileGenerationReplayFence(root)` permite atravesar un symlink ANCESTRAL y crear estructura donde apunta; el test fue acotado a @TempDir y no exfiltró ni modificó datos reales.
2. El primer caso demuestra mkdir en un recorrido de consulta: `FileSql16WalIntentLedger.requireBacking` llama ese constructor tras superar validaciones previas. No se verificó la observación SQL16 completa con ticket/INTENT real en este test; el efecto del componente es evidencia de riesgo potencial transitivo.
3. D2B0B2 funcional sigue **NO-GO**: falta preflight REAL de todo el árbol antes de constructors, sin CREATE o mkdir, con NOFOLLOW de ancestros y confinamiento canónico; owner Maintenance no integrado en C4J1, PRE callback/raw lease, host callback cooperativo, path-to-descriptor/TOCTOU, 5 CAS ID-only, no-replace/crash, G15/Android sin certificar.
4. No repetir pruebas históricas D2A XML5, D1 XML4, B1C XML5, B0A XML3, B0B1 XML3, C4J1 anteriores. D2B0B2A sólo declara tres nuevos efectos Linux/JDK21, no protección global.
5. No conceder `READY` funcional ni tocar `FileGenerationReplayFence.kt` en esta unidad test-only. La próxima unidad debe decidir si implementar lectura de disco sin constructor mutante o parametrizar `DurableRecordDirectory` con modo `EXISTING_READ_ONLY` y rechazar alias ancestral; revisar impacto sobre todos sus consumidores antes de B5.

## B7 — cierre y cola

B7 PASS TEST-ONLY limitado; consumir permiso READY a `BLOCKED`; registrar `last_code_review PASS` en código `8d637e7043b328495334f8e97352cada4d795620`, evidencia este documento, CI y guard, liberar writer. La guardia del commit B7 debe pasar en nuevo checkpoint antes de declarar cierre final.
NEXT `S1B1D2B0B2B` B1–B5: corrección de preflight/alias en lector, contrato PRE/POST tipado sin exportar raw lease, tests de no-mkdir e identidad de rutas. **B2B NO-GO funcional** hasta nueva preauditoría y permiso separado; C4J1, SQL16 ACTIVE, V2 productiva, Apply/pagos/stock real, Auto/Noche y G15 OFF.
