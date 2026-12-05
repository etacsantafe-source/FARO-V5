# FARO V5 — W05-A3 B3C1 original replay-fence bajo owner: B7 PASS scoped XML65

Fecha Argentina: 2026-11-30 / CI UTC 2026-12-01. Rama `work/s3-night-20261102`; unidad `S4_W05_A3A1C4J2S1B1D2B0B3C1_OWNER_BOUND_ORIGINAL_FENCE_READONLY_DEV`.
**B7 PASS ACOTADO DEV Linux/JDK21.** No acredita PRE/POST real, SQLite16 ACTIVE, Android, G15, CAS ni Apply.

## B7 — evidencia, CI y XML originales

- B1–B5 diferencial: `docs/v5/FARO_S4_W05_A3_B3C1_OWNER_BOUND_ORIGINAL_REPLAY_FENCE_B1_B5_20261130.md`, blob `f40ac58070661b581d24274fea0d0cfa2c8994b3`. Checkpoint documental `612d4f87b82eb10813688faaee0c9bb7142b1c6d`, guard `46560930519` **completed SUCCESS**.
- READY independiente exclusivo de cinco rutas: `a4af7d292faa20a484baf896c2c9928d9b24b7c4`, guard `46561107019` **completed SUCCESS**; B6 preflight `FARO_PROTOCOL_PREFLIGHT_PASS` de mismo SHA parent.
- B6 código `326f373644ce893f53e22e4738eae38da7f0a355`, exactamente cinco rutas originales según GitHub diff, `FARO-UNIT:S4_W05_A3A1C4J2S1B1D2B0B3C1_OWNER_BOUND_ORIGINAL_FENCE_READONLY_DEV`:
  1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileGenerationReplayFenceDevExistingTreeReader.kt` blob `8446789257814ce931d74233f1b1dbf343b7d908`: expone observación typed `readOriginalRecordDevOnly`, conserva compatibilidad `isInstalled`, sin CREATES.
  2. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt` blob `d5cb1e0920e21b60d7e32ab8e56a25f01768fada`: observación owner-bound original ticket+phase+full pointer+fence con estados `ABSENT`/`PRESENT_MATCHING`; conflicto y cambios dan excepción, DTO inerte.
  3. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt` blob `36d6cd525f99845b020dbed8853f7488323dfdcc`: 12 nuevas pruebas negativas y positivas B3C1.
  4. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0b2b2-existing-reader.yml` blob `424fe5e5c7cd769c70be61056341613c4f4bccc4`: una línea `jobs.if` para FARO-UNIT D2B0B2B2, sin alterar sus tests.
  5. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0b3c1-original-fence-owner-readonly.yml` blob `c53f56180afcaed69d952974a343f419e2a7ba1f`: CI nueva y verificación XML65.
- Guardia obligatoria B6 `46561436667` **completed SUCCESS** exact SHA. CI nueva `46561436714` **completed SUCCESS** sobre `326f373644ce893f53e22e4738eae38da7f0a355`, job `142349628199`, Linux/JDK21, Gradle `:maintenance:test`, logs originales `BUILD SUCCESSFUL`, `B3C1_ORIGINAL_XML_12_NEW_53_IMPACTED_PASS_65_OF_65`.
- ZIP JUnit original `faro-b3c1-original-fence-owner-original-xml-65`, artifact GitHub `15444749818`, 3330 bytes, digest SHA256 `f91605d507060890889b18b76df60a9e2609cf70d6d69261439bf672cdfc3cf8` **verificado localmente idéntico** contra el archivo descargado. Cuatro XML originales inspeccionados: owner/operation pointer/fence `40/40` (16 B3B2 + 12 B3C0 + 12 B3C1), owner raíz `5/5`, árbol preexistente `9/9`, replay-fence lector original `11/11`. **Total 65/65; failures=0, errors=0, skipped=0.**
- Cinco workflows históricos sobre rutas compartidas: `46561436616`, `46561436721`, `46561436693`, `46561436626`, `46561436620` **completed SKIPPED esperado** por FARO-UNIT. No computarlos como PASS JVM.
- Writer de B6 se liberó antes de CI: `RELEASED` epoch 2553. Este cierre B7 consume READY→BLOCKED y solicita writer final `RELEASED` época 2554 tras el commit; guard final del checkpoint es obligatorio.

## Riesgos que siguen abiertos

B3C1 no publica ni modifica pointer, journal, replay-fence original ni SQL16 ACTIVE. El `FileLock` del owner es advisory y `closedDevHost` cooperativo; la doble observación no es un snapshot atómico frente a actores externos. `ABSENT` observa solo el nombre esperado en un instante; no es permiso. `PRESENT_MATCHING` tampoco garantiza WAL, root descriptor seguro multi-proceso ni ejecución/rollback. El original `FileGenerationReplayFence` mutable permanece intacto y NO se instancia por el observer.

**NEXT B3C2:** B1–B5 diferencial para clasificación meramente diagnóstica de fases + pointer FULL + replay-fence original + acceptedWrites, bajo same-owner. Reutilizar las políticas `Sql16PreSwitchPhasePolicyDev` / `Sql16FullPointerRecoveryPolicyDev` de `store/generation` sin duplicarlas en `maintenance` ni convertir respuestas en permisos. No READY global; necesitará revisar frontera de dependencias entre módulos y C4J1. B3C3 autenticación PRE/POST real y D2B1 migración del owner C4J1 siguen NO-GO. SQL16 ACTIVE, V2 productiva, Apply, pagos, stock real, Auto/Noche, G15 físico y `main`/V4.4 siguen OFF/intactos.
