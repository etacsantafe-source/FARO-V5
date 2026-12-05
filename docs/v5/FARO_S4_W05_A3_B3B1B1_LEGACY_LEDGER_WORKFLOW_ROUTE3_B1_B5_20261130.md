# FARO V5 — B3B1B1 dependencia CI: tres workflows legados del ledger — B1–B5 diferencial

Fecha 2026-11-30; repo `etacsantafe-source/FARO-V5`, rama `work/s3-night-20261102`. HEAD auditado `861486ee8b8fd865f9b317d9a0dfaf662f9617ab`.

**B5 GO CONDICIONAL solo para tres condiciones de enrutamiento por unidad histórica, no para código funcional; B3B1B1 READY anterior suspendido sin usar.** Mantener SQL16 ACTIVE, Apply, V2 productiva, stock/pagos, Auto/Noche y G15 OFF. No tocar main/V4.4.

## B1 — problema observado antes del B6 legítimo
La unidad B3B1B1, auditoría diferencial J1/INTENT ya aprobada en `FARO_S4_W05_A3_S1B1D2B0B3B1B1_J1_TICKET_INTENT_READONLY_B1_B5_20261130.md` (blob `1ea431cbcd560596107d654d20d3b0324b710c50`, guard `46543940949` SUCCESS, READY renovado en `861486ee...`, guard `46545372984` SUCCESS), debe hacer delegación de encode/decode original en `FileSql16WalIntentLedger.kt`. Tres workflows anteriores incluyen esta misma ruta en `on.push.paths` y su primer paso exige permiso de una unidad propia incompatible con el de B3B1B1: `faro-v5-s4-w05-a3a1c4j2s0b0-wal-intent.yml`, `...s0b1a-intent-physical-read.yml`, `...s0b1c2b-borrowed-root-pre.yml`. Sus jobs son respectivamente `sql16-wal-intent-only`, `canonical-sql16-read-under-intent` y `s0b1c2b-borrowed-root-pre`; blobs originales `dd62cf0e135363530aa1d3e71856165e37286e61`, `1fb3c572725b7d84623d9d55ac5a1b49487635fc`, `b94a236b3c1e14405bf34a3c172b5fefc0b4264a`. Todos tienen preflight estricto, sin job-level `if`. Un commit autorizado B3B1B1 dispararía falsos rojos antes de pruebas JVM, el mismo defecto corregido con B7 para B3B0 y B3B1B0. **Todavía no se hizo B6 de B3B1B1**.

## B2 — reutilización de V5 y V4.4
Ningún análogo en V4.4: esto es infraestructura CI y no UX. Reutilizar las dos correcciones B7 de routing ya certificadas B3B0 `6016a472...` y B3B1B0 `e215b153...`. Conservar `on.push.paths`, preflight de identidad, Gradle, XML y artifacts originales, sin volver a ejecutar tests ajenos por el solo cambio de job routing.

## B3 — alternativas y comparación
**ADAPTAR** tres `jobs.<job>.if: contains(github.event.head_commit.message, 'FARO-UNIT:<UNIDAD_HISTORICA>')`, literal exacto de cada workflow y sin condiciones globales. GitHub syntax de `jobs.<job_id>.if` https://docs.github.com/en/actions/reference/workflows-and-actions/workflow-syntax#jobsjob_idif; el mecanismo solo enruta jobs: no sustituye el permiso parent, el preflight ni protección server required. **DESCARTAR** eliminar el lector compartido de `paths`, `continue-on-error`, saltar preflight, aceptar un permiso B3B1B1 en los workflows ajenos o generalizar rutas. La CI histórica legítima y su prueba de regresión pueden seguir ejecutándose desde el workflow nuevo de B3B1B1.

## B4 — unidad exacta, cambios y pruebas
Unidad `S4_W05_A3A1C4J2S1B1D2B0B3B1B1_LEGACY_LEDGER_ROUTE3_FIX_DEV`. Rutas exactas:
1. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s0b0-wal-intent.yml` con una línea en job `sql16-wal-intent-only`, condition token `S4_W05_A3A1C4J2S0B0_SQL16_WAL_INTENT_LEDGER_DEV`.
2. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s0b1a-intent-physical-read.yml` con una línea en job `canonical-sql16-read-under-intent`, condition token `S4_W05_A3A1C4J2S0B1A_SQL16_PHYSICAL_READ_UNDER_INTENT_DEV`.
3. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s0b1c2b-borrowed-root-pre.yml` con una línea en job `s0b1c2b-borrowed-root-pre`, condition token `S4_W05_A3A1C4J2S0B1C2B_SQL16_BORROWED_ROOT_PRE_POINTER_WITNESS_DEV`.
Un commit B6 con FARO-UNIT de esta unidad y diff EXACTAMENTE tres líneas añadidas en tres workflows. Los tres deben dispararse por su archivo pero con job **SKIPPED** esperado para esta unidad ajena, sin falsos FAILURE; guard general SUCCESS. No confundir SKIPPED con PASS de Kotlin.

## B5 — auditoría adversarial, disposición y STOP
GO condicionado a guard documental B1–B5 SUCCESS, permiso READY exact3, guard READY SUCCESS, writer CAS, diff exact3, tres run SKIPPED y guard funcional SUCCESS, luego B7 scoped y permiso consumido. **STOP** ante cambios en `on.push.paths`, steps, XML, Kotlin, mensaje de unit ajena, fallo del gate, writer ocupado, o si aparece otra ruta con el mismo lector y preflight ajeno pendiente. La condición por commit-message no impide spoofing del mensaje, pero el preflight original sigue validando permisos y rutas para commits verdaderos de cada unidad. Aun después del routing no se habilita B3B1B global ni SQL16 ACTIVE. B3B1B1 requiere nuevo permiso propio y CI XML original, con regresiones impactadas genuinas.
