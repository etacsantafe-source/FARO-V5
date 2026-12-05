# FARO V5 — W05-A3 B3B1B0 routing fix — B7 PASS acotado

Fecha 2026-11-30, repo `etacsantafe-source/FARO-V5`, rama `work/s3-night-20261102`.
Unidad `S4_W05_A3A1C4J2S1B1D2B0B3B1B0_WORKFLOW_ROUTE_FIX_DEV`. **B7 PASS exclusivamente para enrutamiento de CI**; NO Kotlin, SQL16 ACTIVE, PRE/POST, root ownership, CAS, WAL, Apply ni Android.

## B7 — evidencia verificada

- B1–B5 diferencial `docs/v5/FARO_S4_W05_A3_B3B1B0_WORKFLOW_ROUTING_FIX_B1_B5_20261130.md`, blob `050c2b0cb497dede70152f7d629c3910d3dcfc72`. Guardia documental `46544529611` completed SUCCESS.
- Permiso READY **exact1** emitido en checkpoint `c3232b0f493cde7c2303bc4117dbf86c2bacfc8f`, guardia `46544700234` SUCCESS; único path `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0b3b1b0-raw-workspace-marker.yml`.
- B6 commit `81366bcc3bb51d0894c43c31f051945679a53fd5`, `FARO-UNIT:S4_W05_A3A1C4J2S1B1D2B0B3B1B0_WORKFLOW_ROUTE_FIX_DEV`; `fetch_commit` mostró exactamente un archivo editado y diff **de una sola línea**: `if: contains(github.event.head_commit.message, 'FARO-UNIT:S4_W05_A3A1C4J2S1B1D2B0B3B1B0_RAW_WORKSPACE_V2_FORMAT_DEV')` en job `b3b1b0-marker`. El `on.push.paths`, los tres paths de preflight, tests JUnit, XML original y upload de artefactos siguen intactos.
- Workflow B3B1B0 del SHA B6: run `46544969108` status completed, conclusion **SKIPPED**; job `142293172696` status completed, conclusion **SKIPPED**. Correcto porque el FARO-UNIT del commit es `ROUTE_FIX_DEV`, no `RAW_WORKSPACE_V2_FORMAT_DEV`. Un verdadero commit B3B1B0 sigue debiendo pasar el preflight exacto y sus pruebas; este filtro de job no acredita seguridad total contra mensajes manipulados.
- Guardia general run `46544969224` **completed SUCCESS** en SHA `81366bcc3bb51d0894c43c31f051945679a53fd5`.
- La CI original B3B1B0 run `46518576490` **SUCCESS** con 40/40 XML originales (12 nuevos y 14+14 de regresiones impactadas). Este B6 no tocó Kotlin: NO se repitieron tests ni se atribuye un nuevo PASS JVM a run SKIPPED.
- Writer liberado RELEASED época 2522 tras B6 antes de CI. Este B7 consume READY a BLOCKED y deja writer RELEASED época 2523, con guardia documental final pendiente de verificación en su SHA propio.

**B7 PASS scoped routing** evita el falso rojo de preflight al cambiar el lector compartido bajo otra unidad. No convierte job SKIPPED en tests PASS, no rebaja el protocolo, no garantiza protección required status de servidor, ni sustituye B7 de B3B1B1.

## Próximo trabajo
Retomar B3B1B1: auditoría J1 + INTENT B1–B5 ya publicada en `FARO_S4_W05_A3_S1B1D2B0B3B1B1_J1_TICKET_INTENT_READONLY_B1_B5_20261130.md`, blob `1ea431cbcd560596107d654d20d3b0324b710c50`, guard `46543940949` SUCCESS. READY exact5 anterior se revocó SIN código por la dependencia de routing, y requiere permiso NUEVO contra HEAD actual y guard propio; no heredarlo. B3B1B2 all-journal y luego owner-bound B3B2/B3C; B3B1B global NO-GO. SQL16 ACTIVE, V2 productiva, Apply, stock, pagos, Auto/Noche, G15 físico OFF. Main/V4.4 intactos.
