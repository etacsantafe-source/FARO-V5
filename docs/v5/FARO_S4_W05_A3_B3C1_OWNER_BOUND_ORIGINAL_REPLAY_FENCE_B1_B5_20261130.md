# FARO V5 — W05-A3 B3C1: replay-fence ORIGINAL con dueño y operación, B1–B5 diferencial

Fecha argentina: 2026-11-30. Rama `work/s3-night-20261102`. HEAD de evidencia `4dce07167bb376d2e4449e8de686d89e65365706`. Unidad `S4_W05_A3A1C4J2S1B1D2B0B3C1_OWNER_BOUND_ORIGINAL_FENCE_READONLY_DEV`.

**B5 GO CONDICIONAL** exclusivamente para observación estructural inerte DEV Linux/JDK21 del replay-fence original, bajo el owner Maintenance B3C0. No es permiso READY, no publica pointer/journal, y nunca transforma ausencia de fence en permiso PRE/POST, Apply ni SQL16 ACTIVE. B3C global sigue **NO-GO**.

## B1 — evidencia real y contradicción que corrige B3C1

- B3C0 B7 PASS scoped checkpoint `4dce07167bb376d2e4449e8de686d89e65365706`, original XML **42/42**, CI `46559450783` SUCCESS, guard `46559861908` SUCCESS, permiso BLOCKED y writer RELEASED época 2550. `FileSql16DevRootLeaseOwner.kt` blob `cd140658cfe16eea6068c1a2b5c1836864728b43`: bajo gate y único FileLock real del owner observa `J1 + INTENT + ultimo journal + pointer FULL`, pero **no** replay fence. No repetir B7 B3C0.
- D2B0B2B2 lector real `FileGenerationReplayFenceDevExistingTreeReader.kt` blob `65fc24b4715d8b2b5d98ae889d392657cfab8ec7` **ya existe** y lee únicamente árbol preexistente con `SecureDirectoryStream`, `NOFOLLOW_LINKS`, tamaño acotado, `unix:nlink==1`, filename secuencia EXACTA 1, envelope original, root checks. Pruebas `Sql16ReplayFenceExistingTreeReaderT2Test` 11/11 B7 histórico (reutilizar, no rehacer). **B1 brecha auténtica:** `isInstalled(kind,target)` devuelve `false` tanto si falta el registro como si el registro tiene otro kind o generationId y se colocó bajo nombre del target; ese Boolean no puede justificar un PRE sin fence.
- `FileGenerationReplayFence.kt` blob `130d05b9203f5cce9273368f38ee124aa8d9e5a2` es el writer original; su constructor usa `DurableRecordDirectory` (`Files.createDirectories`). Nunca instanciarlo desde el observador, ni cambiar códec/writer. El lector seguro ya implementa el mismo envelope DataInputStream; reutilizarlo sin duplicarlo en otro archivo.
- D2B0B2B2 workflow legado `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0b2b2-existing-reader.yml` blob `769eb9f21a05a8227ffeb2aa25c5e628eccff24d` observa cambios en el lector compartido, pero su job no tiene `jobs.if` filtrado por su FARO-UNIT; dispararía su preflight READY histórico y fallaría espuriamente. Corregir en B6 exclusivamente la línea de routing de ese job, bajo el mismo permiso exact5 y regresión B3C1 real.
- Otros owners B3A/B3B2/B3C0 tienen routing `jobs.if` y deben quedar SKIPPED esperado con B3C1. No hay Android API35/G15 ni activación SQL16 por esta fase.

## B2 — comparación V4.4 y reutilización

V4.4 es referencia únicamente para UX; NO aporta autenticación durable de replay-fence/owner. Reusar *íntegramente* el lector D2B0B2B2, J1/INTENT, `observeOriginalOperationPointerPhaseDevOnly`, `gate.withQuiescedMaterialWrites`, Fixture B3B2/B3C0, `MaintenancePathIdentity`, `GenerationReplayFenceRecord`, codecs originales; sin nuevo owner, segundo lock, nuevo ledger, ni constructor mutante. Los 11 tests D2B0B2B2 y 42 B3C0 son **regresión impactada, no trabajo a reinventar**.

## B3 — alternativas y elección

- A. Llamar `FileGenerationReplayFence(root).isInstalled`: **DESCARTAR**, constructor crea directorios o sigue bootstrap symlink (D2B0B2A).
- B. Llamar `FileGenerationReplayFenceDevExistingTreeReader.isInstalled` y usar false como ausencia demostrada: **DESCARTAR**, confunde registro conflictivo con ausencia.
- C. Duplicar el decoder en owner o reinterpretar ausencia con Path.exists: **DESCARTAR**, códec duplicado y riesgo TOCTOU.
- D. **ELEGIDA**: refactor **exclusivamente aditivo/compatible** del lector DEV D2B0B2B2 para exponer `readOriginalRecordDevOnly(generationId): GenerationReplayFenceRecord?` bajo sus mismas verificaciones SDS; `isInstalled` original delega al método y compara valor. Ausencia de nombre válido = null; registro existente incompatible = dato tipado; malformed/symlink/hardlink/corrupt = fail-closed.
  El owner ofrece `observeOriginalOperationPointerPhaseFenceDevOnly(operationId)` que mantiene su mismo FileLock y gate, obtiene observación B3C0 original antes/después, lee dos veces el fence original para el target exactamente declarado en J1+INTENT, exige kind RESTORE + generation exacta cuando está presente, compara ambos resultados y devuelve DTO inerte con estado `ABSENT` o `PRESENT_MATCHING`. Conflicto se rechaza, no se devuelve `ABSENT`. No publicar hechos sobre otros target.
- E. Crear una autoridad PRE/POST, CAS, `canApply`, witness persistido, clon de `Sql16PreSwitchPhasePolicyDev`, migrar C4J1, tocar WAL o root lease: **DESCARTAR**.

## B4 — unificación y alcance exacto B6: CINCO rutas

1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileGenerationReplayFenceDevExistingTreeReader.kt`: método tipado DEV nuevo; preservar semántica `isInstalled` y validación original de SDS/identidad/records; ninguna escritura.
2. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt`: sólo DTO estado `ABSENT|PRESENT_MATCHING` y método owner-bound, sin exportación de lease, sin clasificación PRE/POST.
3. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt`: **12 nuevas pruebas B3C1** encima del fixture original: ausente sin mutar; fence original legítimo; target N+1 con fence; conflicto kind; conflicto generation/prefix; filename seq2; envelope corrupto; symlink; hardlink; owner revocado; owner cerrado; raíz reemplazada. Los 28 tests B3B2+B3C0 permanecen.
4. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0b2b2-existing-reader.yml`: exclusivamente `jobs.existing-replay-reader.if` con FARO-UNIT de la propia D2B0B2B2. SKIPPED esperado al ejecutar B3C1.
5. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0b3c1-original-fence-owner-readonly.yml`: nuevo Linux/JDK21, `FARO-UNIT:S4_W05_A3A1C4J2S1B1D2B0B3C1_OWNER_BOUND_ORIGINAL_FENCE_READONLY_DEV` y preflight exact5 del HEAD^; ejecutar solo suites impactadas 40 owner + 5 owner raíz + 9 árbol + 11 lector replay **65/65 XML originales**; artifacts aún en RED; guard obligatorio y viejos jobs SKIPPED no cuentan tests.

**API DEV sin autoridad:** `ObservedDevOwnerPointerPhaseFence(pointerPhase, replayFence: OriginalDevReplayFenceState)`. `PRESENT_MATCHING` no acredita contenido WAL, single-writer externo o permiso de switch. `ABSENT` es observación efímera de una ruta bajo FileLock advisory, no prueba de ausencia global/atómica; no debe guardarse ni alimentarse como permiso a política de activación.

## B5 — adversarial, criterio STOP y fronteras

**B5 CONDICIONAL GO sólo D2B0B3C1** si no aparece CREATE/mkdir en observación; el reader rechaza conflicto kind/generation, envelope, filename seq2, symlink, hardlink, root replacement; el owner rechaza closed/host revoked, source/target fuera del par J1/INTENT, cambios durante doble lectura y NoSDS, y el workflow legado queda inerte en unit ajena. Los tests de D2B0B2B2 deben conservar su comportamiento 11/11.
Stop y RED_FIX si cambia la API original de escritura, se debilita `isInstalled` o se abandona fail-closed, hay preflight inesperado de workflow legado, diferencia de prueba XML, o se requiere tocar rutas fuera exact5. Requiere guard documental SUCCESS, READY exact5 nuevo en commit documental independiente, guard READY SUCCESS, preflight B6, CI/JUnit XML 65, B7 PASS o RED_FIX, cierre permiso BLOCKED y writer RELEASED CAS.

**B5 global NO-GO:** no puede autorizar C4J1 PRE/POST real ni SQL16 ACTIVE: falta migrar C4J1 a owner único, autenticar host/descriptores y WAL de cinco DB, eliminar cinco rutas legacy ID-only de CAS full, demostrar crash/recovery/rollback/snapshot multiDB, Android API35/G15 físico. V2 productiva, Apply, pagos, stock real, Auto/Noche OFF, `main`/V4.4 intactos.
