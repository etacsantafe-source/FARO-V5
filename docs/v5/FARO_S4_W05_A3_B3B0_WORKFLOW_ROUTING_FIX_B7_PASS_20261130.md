# FARO V5 — W05-A3 B3B0 workflow routing fix — B7 PASS scoped

2026-11-30; repo `etacsantafe-source/FARO-V5`, rama `work/s3-night-20261102`.
Unidad `S4_W05_A3A1C4J2S1B1D2B0B3B0_WORKFLOW_ROUTE_FIX_DEV`. **B7 PASS de enrutamiento de CI**, no de código de negocio, Android, WAL, PRE/POST, Apply ni SQL16 ACTIVE.

## B7 — alcance, pruebas y decisión

- B1–B5 diferencial `docs/v5/FARO_S4_W05_A3_B3B0_WORKFLOW_ROUTING_FIX_B1_B5_20261130.md`, blob `bdb0020a713494edb3d61c90f25fe183310c88bf`, guard documental `46519384716` SUCCESS.
- Permiso READY **exact1** publicado en checkpoint `6989993db9a96b97eba403acbce4616d73fa5ad5`, guard `46519618813` SUCCESS.
- Commit B6 `844053f9f09a3a813ab7a6cc00dc2d196bd37cf8` con `FARO-UNIT:S4_W05_A3A1C4J2S1B1D2B0B3B0_WORKFLOW_ROUTE_FIX_DEV`. `fetch_commit` verificó exactamente **un archivo** modificado: `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0b3b0-existing-record-snapshot.yml`, y diff exclusivamente comentarios/condición de job `if: contains(github.event.head_commit.message, 'FARO-UNIT:S4_W05_A3A1C4J2S1B1D2B0B3B0_EXISTING_RECORD_SNAPSHOT_DEV')`. No borró `on.push.paths`, preflight exact3, 14 XML ni upload.
- Workflow B3B0 del commit B6: run `46519836887` **completed SKIPPED**, job `142205298724` **completed SKIPPED**, confirmado como resultado esperado porque el commit pertenece a ROUTE_FIX, no a B3B0. Un commit legítimo de B3B0 sigue disparando el job con el preflight exacto, fail-closed.
- Guardia funcional `46519836932` **completed SUCCESS**, unit/paths de la modificación verificados.
- Antes de routing fix, el rojo histórico `46518576076` en commit ajeno `a2e934387242aefff03fef99a691f8a8db520d69` fue por disparo innecesario y preflight incorrecto de B3B0. No se puede transformar retroactivamente a SUCCESS. La CI genuina B3B1B0 `46518576490` **SUCCESS**, XML ORIGINAL **40/40 PASS** (12 nuevas + B3B0/B3B1A 14+14 impactadas), artefacto `15425469785`, ZIP SHA256 `5bdd4c8aed8c689026db321a635c4ebfd4b16689b5cc559d8e7f40096bae2467`. No reejecutar tests de Kotlin por este cambio de routing que no tocó Kotlin.
- Writer fue RELEASED época 2516 antes de la CI de routing. Esta B7 consume READY a BLOCKED, exige writer RELEASED 2517 y guardia final SUCCESS.

**B7 PASS scoped** significa únicamente que el workflow no presenta el falso rojo para un commit no-B3B0, sin relajación de su condición exacta. No garantiza que un autor malicioso no pueda manipular un mensaje commit o desactivar GitHub Actions; la guardia y permiso siguen prevaleciendo, con límite de no ser required branch-protection confirmado.

## Próximo diferencial

Continuar con B3B1B1 ticket J1 + INTENT: extraer codec privado original sin cambiar representación/semántica, leer via SDS sin crear directorios ni ledger/lock, comprobar checksum de ticket y SHA del INTENT de operación. B3B1B2 escaneo de TODAS las operaciones journal, B3B2/B3C owner-bound, D2B1 C4J1 después. B3B1B global NO-GO, SQL16 ACTIVE, V2 productiva, pagos, Apply, Auto/Noche, stock real, G15 físico OFF. Main/V4.4 intactos.
