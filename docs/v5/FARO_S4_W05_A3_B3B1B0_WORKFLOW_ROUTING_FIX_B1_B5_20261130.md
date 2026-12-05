# FARO V5 — B3B1B0 ROUTE_FIX — B1–B5 diferencial CI

Fecha: 2026-11-30. Rama `work/s3-night-20261102`. HEAD auditado `1ae50a5da6d832a434a2574ceda73efc629b9c04`.
**B5 GO condicional SOLO para UNA línea de job-level routing en workflow B3B1B0. NO-GO para B3B1B1 B6 mientras no pase este routing B7.**
B3B1B0 RAW marker XML ORIGINAL 40/40 PASS, CI `46518576490`, B7 publicada en `FARO_S4_W05_A3_S1B1D2B0B3B1B0_B7_PASS_RAW_FORMAT_XML40_20261130.md`; no repetirla por fix no Kotlin. Reutilizar `FARO_S4_W05_A3_B3B0_WORKFLOW_ROUTING_FIX_B1_B5_20261130.md` y su B7 ya PASS en `6016a472...`. El permiso B3B1B1 READY exact5 había pasado guard `46544155484`, pero queda consumido a BLOCKED por dependencia descubierta; **ningún código B3B1B1 se escribió**.

## B1 — brecha concreta
Workflow `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0b3b1b0-raw-workspace-marker.yml` blob `4f61971810ded35e295b4084259f0327f0f6f54a` tiene `on.push.paths` que incluye lector compartido `FileSql16DevExistingRecordSnapshotReader.kt` y preflight que exige `FARO-UNIT:S4_W05_A3A1C4J2S1B1D2B0B3B1B0_RAW_WORKSPACE_V2_FORMAT_DEV` y tres paths propios. B3B1B1 necesita cambiar el lector legítimamente bajo permiso distinto: dispararía workflow B3B1B0 y falso FAILURE de preflight antes de correr Gradle, exactamente clase de defecto ya demostrada para B3B0 en run rojo histórico `46518576076`, corregida con `B3B0_WORKFLOW_ROUTING_FIX_B7_PASS`. El B3B1B0 histórico verde no se altera ni se reescribe.

## B2 — reutilización y V4.4
No hay equivalente de rutas de Actions en UX V4.4. Reutilizar solución de B3B0: preservar `on.push.paths` (incluso lector compartido), todos steps preflight/Gradle/validación XML/upload originales, y añadir solo condición de job por unit. No repetir B3B0 ni la matriz integral D2.

## B3 — alternativas
**ADAPTAR** `jobs.b3b1b0-marker.if: contains(github.event.head_commit.message, 'FARO-UNIT:S4_W05_A3A1C4J2S1B1D2B0B3B1B0_RAW_WORKSPACE_V2_FORMAT_DEV')`. GitHub Actions job-level `if` es mecanismo de routing y NO autorización. Condición exacta conserva FAIL-CLOSED para commits B3B1B0 genuinos con preflight exact3. **DESCARTAR** borrar el path compartido, `continue-on-error`, modificar el gate global, permitir token ajeno, relajar preflight o cambiar el XML original. Referencia patrón ya certificado B3B0 y docs primarias GitHub Actions job conditions https://docs.github.com/en/actions/reference/workflows-and-actions/workflow-syntax#jobsjob_idif.

## B4 — unidad, único path y aceptación
Unidad `S4_W05_A3A1C4J2S1B1D2B0B3B1B0_WORKFLOW_ROUTE_FIX_DEV`.
Permiso futuro READY exact1 **únicamente** `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0b3b1b0-raw-workspace-marker.yml`.
Una sola línea `if:` dentro de `jobs.b3b1b0-marker`, sin modificar steps, `on.push.paths`, tests ni contenido del preflight exact3. El commit B6 lleva `FARO-UNIT` de ROUTE_FIX y sólo modifica ese workflow. Debe dispararse el workflow por su propio archivo y dejar job SKIPPED esperado (no SUCCESS de Kotlin), guard obligatorio SUCCESS. No reejecutar XML40 por condición de routing; conservar XML originales del SHA B3B1B0.

## B5 — auditoría adversarial y STOP
GO condicionado a guard B1–B5 SUCCESS, permiso READY exact1 por commit documental separado, guard READY SUCCESS, CAS writer, diff de una condición y B7 scoped tras verificar job SKIPPED + guard SUCCESS, permiso consumido y writer RELEASED.
STOP si el job se ejecuta con ROUTE_FIX, si se desactiva preflight para commits de B3B1B0, si cambia Kotlin, `on.push.paths`, upload o suite, si el guard está rojo, o si el routing altera otro workflow. Un mensaje spoof podría activar el job pero su preflight sigue siendo el gate; no prometer branch required protection. Tras B7, reabrir permiso B3B1B1 exact5 en HEAD nuevo con evidencia previa vigente y guard; no heredar su READY consumido.
SQL16 ACTIVE, V2 productiva, Apply, pagos, stock real, Auto/Noche, G15 OFF; main/V4.4 intactos.
