# FARO V5 · S1B1D2B0B2A — Replay-fences path side-effects JUnit DEV (B1–B5)

Fecha 2026-11-30, baseline `3ecbec80e88c7d0bffd221ce53787143f6d5ef4c`, rama work/s3-night-20261102.
Unidad exacta `S4_W05_A3A1C4J2S1B1D2B0B2A_REPLAY_FENCE_PATH_EFFECTS_TEST_DEV`.
**B5 GO CONDICIONAL TEST-ONLY: exactamente tres tests JVM nuevos y su workflow, tras guard documental verde + permiso READY exact2 independiente. NO-GO funcional SQL16.**

## B1 — evidencia específica y delta

`FileGenerationReplayFence.kt` blob `130d05b9203f5cce9273368f38ee124aa8d9e5a2` usa `DurableRecordDirectory(root/bootstrap/replay-fences)` en init. `DurableRecordFiles.kt` blob `608097f740bcbabf927db13bc18983e74df81c37` ejecuta `Files.createDirectories` y sólo chequea `Files.isSymbolicLink` de directorio final. `FileSql16WalIntentLedger.kt` blob `8133a14a31cd7ab8e6291425ae688fdd8dd81862`, `requireBacking` llama `FileGenerationReplayFence(root).isInstalled(...)` al alcanzar validación de journal. No existe prueba B7 propia que mida efecto en replay-fences ausente o alias del padre; B0B1 sólo midió constructor ledger sin ejecutar `requireBacking`.
B0B1 B7 PASS CI `46427098108` (3/3), guard `46427839724` SUCCESS; no repetir su suite. El documento madre D2B0B2 de este checkpoint mantiene NO-GO para API funcional.

## B2 — reutilización

Reusar `FileGenerationReplayFence`, `StorageGenerationId`, `MaintenanceOperationKind.RESTORE`, `Files.walk`, `@TempDir` y JUnit5 sin mocks. V4.4 sin equivalente de root replay-fences; no repetir B0B1 ni D2A. `isInstalled` devuelve falso sin registro, lo que permite aislar creación del directorio del contenido persistido.

## B3 — alternativas

A) Prueba de constructor en ausencia de replay-fences → **USAR**, nuevo efecto específico.
B) Prueba con carpeta preexistente y snapshot de nombre/tipo/fileKey/tamaño → **USAR**, no declarar atime/ctime.
C) Prueba con bootstrap como symlink a subdirectorio descartable dentro de @TempDir para detectar atravesamiento por ancestro → **USAR como caracterización adversarial, incluso si revela aceptación insegura**. Si el runner difiere, reportar RED_FIX y revisar hipótesis, no enmascarar.
D) Mock/falso FileGenerationReplayFence que no llame al constructor → **DESCARTAR**.
E) Hacer refactor de persistencia/producción o exigir no-replace durante este test → **DESCARTAR**.
Fuentes primarias `Files.createDirectories`, `NOFOLLOW_LINKS` Java21 y archivos FARO citados.

## B4 — alcance exacto y pruebas

Rutas NUEVAS exactas permitibles para B6:
1. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16ReplayFencePathEffectsT2Test.kt` (JVM test only).
2. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0b2a-replay-path-effects.yml` (workflow de test sólo).

Suite `Sql16ReplayFencePathEffectsT2Test`, tres casos prefijo `s1b1d2b0b2a`:
- `s1b1d2b0b2aMissingReplayFenceDirectoryCreatedByRead`: bootstrap creado, replay-fences faltante; `isInstalled(RESTORE, test-generation)` devuelve false Y CREA replay-fences vacío; no instalación de fence.
- `s1b1d2b0b2aPreexistingReplayFenceTreeKeepsIdentityOnRead`: bootstrap/replay-fences preexistentes; snapshot entradas relativas, fileKey, tipo, tamaño; lectura real `isInstalled` false y árbol sin cambios estructurales.
- `s1b1d2b0b2aSymlinkBootstrapAncestorTraversedByRead`: bootstrap es symlink a `root/alias-target` temporal; lectura `isInstalled` acepta y crea `alias-target/replay-fences`. **Evidencia de riesgo, NO aceptación de seguridad**; si no atraviesa, no asumir PASS ni debilitar test.

Workflow: trigger push rama y dos paths; preflight parent READY exact2 vía script `scripts/quality/faro-protocol-gate.py`, diff exact2 sin src/main, Java21, sólo `:maintenance:test --tests ar.com.faro.v5.maintenance.Sql16ReplayFencePathEffectsT2Test`, original XML exact `(3,0,0,0)` y nombres esperados, artifact XML original `if: always()`. No Android, no permisos de escritura, egress o secrets.

## B5 — adversarial y decisión

**GO limitado a B6/B7 test-only tras guard y permiso.** Validar realmente los symlinks/entry snapshots sin usar archivos fuera del @TempDir. Un PASS de prueba que observe comportamiento inseguro se documenta como hallazgo y mantiene el NO-GO productivo. Fail closed si creación distinta o test inesperado, verificar XML original, diff exact2, SHA/guard de código, B7 final, consumo READY y liberación writer CAS. Cualquier funcional/callback/preflight productivo, C4J1, CAS y SQL16 ACTIVE sigue NO-GO.
B1–B5 preparados; B6/B7 NOT_RUN; no READY hasta guard documental SUCCESS.
