# FARO V5 — W05-A3 S1B1D2 B3B0 ROUTE_FIX — B1–B5 diferencial CI únicamente

Fecha 2026-11-30. Rama `work/s3-night-20261102`. HEAD auditado `42934ba58faa966301e68a8fe426fcc1111d48b5`.
**B5 GO condicional para UNA modificación de workflow, NO-GO para código funcional, SQL16 ACTIVE, PRE/POST, C4J1, CAS y Android.**
Reutilizar contrato integral `docs/v5/FARO_S4_W05_A3_S1B1D2_INTEGRAL_UNIFIED_B1_B5_EXECUTION_CONTRACT_20261130.md` y cierre B3B1B0 `docs/v5/FARO_S4_W05_A3_S1B1D2B0B3B1B0_B7_PASS_RAW_FORMAT_XML40_20261130.md`; sin rehacer 40 XML certificados.

## B1 — reproducción exacta del problema
Workflow histórico `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0b3b0-existing-record-snapshot.yml` blob `9c2fa35bec8ad67d80f3ff41a33e986cee7583b1` tiene `on.push.paths` al **lector compartido** `FileSql16DevExistingRecordSnapshotReader.kt` y exige `FARO-UNIT:S4_W05_A3A1C4J2S1B1D2B0B3B0_EXISTING_RECORD_SNAPSHOT_DEV` en el preflight, sin discriminar el commit externo en el job.
Cambio genuino B3B1B0 SHA `a2e934387242aefff03fef99a691f8a8db520d69` actualizó ese lector bajo su propio permiso READY exact3. Workflow B3B0 run `46518576076` **FAILURE** en primer paso de preflight por unit ajena; NO ejecutó Gradle y su rojo es de routing. Guardia de protocolo `46518576142` SUCCESS, workflow propio B3B1B0 `46518576490` SUCCESS y XML ORIGINAL 40/40 (12 nuevos + 28 regresiones B3B0/B3B1A). Artefacto ZIP `15425469785`. B7 B3B1B0 checkpoint `42934ba58faa966301e68a8fe426fcc1111d48b5`, guard final `46519124181` SUCCESS, permiso BLOCKED, writer RELEASED 2513.

## B2 — reutilización sin repetir trabajo
El `on.push.paths` sigue detectando cambios del lector compartido; es correcto activar auditoría de alcance pertinente, pero NO tiene derecho a fallar por `FARO-UNIT` ajena cuando otra CI ejecuta regresiones impactadas. Mantener todo el workflow B3B0 original (preflight exact3, Gradle, XML original14, upload). No cambiar código de B3B0, marcador, ticket, INTENT, scripts de protocolo ni tests. La CI nueva de B3B1B0 ya realizó los 14 B3B0 impactados; no reejecutarlos por un ajuste de routing no funcional.

## B3 — alternativas y selección
- **ADAPTAR**: añadir una única condición de job `if: contains(github.event.head_commit.message, 'FARO-UNIT:S4_W05_A3A1C4J2S1B1D2B0B3B0_EXISTING_RECORD_SNAPSHOT_DEV')`, sin cambiar la lógica del preflight. Para B3B1B0 y este fix, workflow se dispara pero job B3B0 queda SKIPPED, sin rojo falso. Para commits de B3B0 genuinos, el job se ejecuta, verifica READY y los tres archivos y puede fallar ante manipulación: fail-closed. Un commit mezclado que contenga el token B3B0 y otras rutas sigue fallando preflight; la condición no autoriza nada.
- **DESCARTAR** eliminar workflow, relajar `FARO-UNIT`, ignorar preflight, omitir original XML, silenciar `continue-on-error`, autorizar todas las unidades o reescribir el gate común. No usar `paths-ignore` sobre el lector, ya que bloquea future suite B3B0 legítima.
- `if` a nivel job no altera archivos originales y no es un control de seguridad exclusivo (mensajes spoof), es solo routing; el permiso/policy original sigue siendo autoridad para B3B0.

## B4 — unidad y prueba exacta
`S4_W05_A3A1C4J2S1B1D2B0B3B0_WORKFLOW_ROUTE_FIX_DEV`.
Un único path funcional permitido después de guard B1–B5 SUCCESS y READY **exact1**:
`.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0b3b0-existing-record-snapshot.yml`.
Código de solución EXACTO: una sola condición `if:` bajo `jobs.b3b0-existing-snapshot` (sin remover steps, preflight, `on.push.paths` ni test/artefactos), mensaje de commit con FARO-UNIT propia. Verificar por `fetch_commit` una ruta, diff una línea; comprobar run del workflow disparado por el propio cambio muestra job **SKIPPED** y no FAILURE (porque commit no tiene `FARO-UNIT` B3B0); guard obligatorio general SUCCESS. No prometer nuevo XML al cambiar únicamente routing; conservar evidencia XML40 original del B3B1B0 SHA, además del B3B0 XML14 certificado históricamente.

## B5 — GO acotado y STOP
GO condicional solamente workflow exact1: guard documental verificado, permiso individual READY, guard READY, writer CAS real contra HEAD, commit de una línea, run job SKIPPED, guard SUCCESS, B7 doc y permiso BLOCKED, writer RELEASED. STOP si job B3B0 se ejecuta para routing fix y falla, si se permite saltar preflight de commits verdaderos B3B0, si cambia más que una línea, si CI original de B3B1B0 fuese falsa, si el workflow no se dispara o si requiere retocar código/otros workflow. No convertir SKIPPED en prueba de Kotlin, WAL, propietario ni SQL16 ACTIVE. El rojo `46518576076` histórico no puede borrarse y debe citarse con su causa.

Después, B3B1B1: ticket J1/INTENT existentes pero codec privados en ledger; B3B1B2: all-journal exhaustive; cada uno B1–B5 diferencial + permiso propio. Mantener OFF V2 productiva, SQL16 ACTIVE, Apply, pagos, stock real, Auto/Noche, G15; no tocar main/V4.4, APIs pagas, ISO/IRAM.
