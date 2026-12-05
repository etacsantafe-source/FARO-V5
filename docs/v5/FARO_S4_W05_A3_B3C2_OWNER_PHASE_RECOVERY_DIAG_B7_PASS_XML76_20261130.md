# FARO V5 — W05-A3 B3C2, diagnóstico owner/puntero/fase/recovery — B7 PASS XML76

Fecha Argentina 2026-11-30; CI UTC 2026-12-01. Rama `work/s3-night-20261102`; unidad `S4_W05_A3A1C4J2S1B1D2B0B3C2_OWNER_PHASE_RECOVERY_DIAG_DEV`.

**B7 PASS ACOTADO**: solo adaptador `internal` diagnóstico DEV sin efectos de filesystem, con DTO forjable y 20 nuevas pruebas sintéticas. Las decisiones NO son tickets PRE/POST, permisos de CAS, testigos runtime, ejecución de recovery/rollback ni SQL16 ACTIVE.

## B7 — trazabilidad, código y XML originales

- Auditoría B1–B5: `docs/v5/FARO_S4_W05_A3_B3C2_OWNER_PHASE_RECOVERY_DIAGNOSTIC_B1_B5_20261130.md`, blob `d1c13df9a8764af374330cd109c829cd6251ff9c`, checkpoint `bd317e009728960586deb6c40ed55bfec9781937`, guard `46562625398` **completed SUCCESS**.
- READY EXACT3 separado: checkpoint `43f592d414f9d668bbd5257f0a7b61d2777e42d1`, guard `46562801330` **completed SUCCESS**; preflight B6 `FARO_PROTOCOL_PREFLIGHT_PASS` sobre HEAD padre y tres rutas.
- B6 código `04f51875a123eaf9977f12e0f773013e35a6f346`, diffs GitHub de tres archivos **nuevos**, unidad `FARO-UNIT:S4_W05_A3A1C4J2S1B1D2B0B3C2_OWNER_PHASE_RECOVERY_DIAG_DEV`:
  1. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/Sql16OwnerBoundPhaseDiagnosticDev.kt` blob `8d60fec73e3bad567b41f4da2545aec91edd8fa8`: llamada opcional al dueño B3C1, reconstrucción temporal journal, reusa ambos clasificadores originales sin autoridad ni I/O.
  2. `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/Sql16OwnerBoundPhaseDiagnosticDevTest.kt` blob `60dc6ae3b513da7289431609f685b4477a885e67`: 20 casos nuevos, exclusivamente DTO sintético.
  3. `.github/workflows/faro-v5-s4-w05-a3-b3c2-owner-phase-diagnostic.yml` blob `833923100cc41178f1904d2332c380b2e048f472`: exact3 y 76 XML originales con artifact aun en fallo.
- Guardia B6 `46563093372` **completed SUCCESS**, SHA exacto `04f51875a123eaf9977f12e0f773013e35a6f346`.
- CI B3C2 `46563093380` **completed SUCCESS**, SHA `04f51875a123eaf9977f12e0f773013e35a6f346`, job `142355247412`, JDK21 y Gradle `:store:generation:test`; log `BUILD SUCCESSFUL` y `B3C2_ORIGINAL_XML_20_NEW_56_POLICY_REGRESSION_PASS_76_OF_76`.
- Artifact original ZIP `faro-b3c2-owner-phase-diagnostics-original-xml-76`, GitHub ID `15447026687`, size 2807 bytes, digest SHA256 `af1a0d9a9a03355d02121c9b2e13ad1a65fd635086e3628ce581e36846b27929`. Descargado e **independientemente verificado en contenedor local**: SHA256 igual al anunciado; tres suites XML auténticas con `failures=0`, `errors=0`, `skipped=0`:
  - `Sql16OwnerBoundPhaseDiagnosticDevTest`: **20/20** nuevos.
  - `Sql16PreSwitchPhasePolicyDevTest`: **16/16** regresión original.
  - `Sql16FullPointerRecoveryPolicyDevTest`: **40/40** regresión original.
  - **TOTAL 76/76 PASS.** Tests anteriores de las políticas NO se reescribieron ni se reclaman como nuevos.
- Writer B6 se liberó antes de CI: **RELEASED epoch 2557**. Este cierre consume el único READY B3C2 a BLOCKED, solicita writer final RELEASED epoch 2558 y guard de checkpoint final.
- CI general no específica `faro-v5-v2-core-directed.yml` se activó por su filtro amplio `v5/store/generation/src/main/**`; run `46563093286` al cierre documental: **in_progress (NOT CERTIFIED)**. Su compilación aislada V2/manifiestos había pasado; no incluir esta ejecución en XML76 ni inventar PASS si no está terminada. Si resulta RED, detener siguiente funcional y auditar causa separada. V2 PRODUCTIVA permanece OFF.

## Alcance y riesgo residual — NO-GO activo

B3C2 llama `owner.observeOriginalOperationPointerPhaseFenceDevOnly` una vez si se usa el camino owner, y clasifica una COPIA de solo datos con las dos políticas existentes. Los tests nuevos son sintéticos: **NO** equivalen a nuevos tests de lock/filesystem, PRE/POST auténticos, CAS, Android o SQLite; los 65/65 B3C1 son evidencia previa separada. Los DTO observados son públicamente construibles/falsificables y su instante caduca; el diagnóstico no tiene método `apply`, `compareAndSet`, `publish` ni facultades de writer. El owner mantiene FileLock advisory y host cooperativo, no excluye adversarios no cooperativos.

Guard contra retorno rollback N+2: el owner B3C0/B3C1 todavía no admite ese FULL pointer; B3C2 rechaza N+2 incluso si la política pura S1A sabe clasificarlo. `ROLLBACK_TARGET_REQUIRES_NEW_WITNESS`, `PRE_WITNESS_REQUIRED` y `POST_WITNESS_REQUIRED` son avisos, no testigos emitidos.

**NEXT B3C3:** B1–B5 diferencial (y dependencia D2B1) para PRE/POST real y unificación de owner C4J1, inicialmente NO-GO sin garantía de evitar doble FileLock, legacy constructors mkdir ni autenticación de host. Diferir C4J1, CAS FULL de cinco escritores legacy, WAL y crash/recovery a permisos individuales; SQL16 ACTIVE, V2 productiva, Apply, pagos, stock real, Auto/Noche y G15 físico siguen OFF. main y V4.4 intactos. **Ningún READY heredado para B3C3.**
