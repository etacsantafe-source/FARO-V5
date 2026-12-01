# FARO V5 — tres workflows legacy Ledger ROUTE3 — B7 PASS acotado

Fecha 2026-11-30. Repo `etacsantafe-source/FARO-V5`, rama `work/s3-night-20261102`. Unidad `S4_W05_A3A1C4J2S1B1D2B0B3B1B1_LEGACY_LEDGER_ROUTE3_FIX_DEV`. B7 PASS **solo enrutamiento CI, no código Kotlin**.

## B7 — evidencias comprobadas
- B1–B5 diferencial: `FARO_S4_W05_A3_B3B1B1_LEGACY_LEDGER_WORKFLOW_ROUTE3_B1_B5_20261130.md`, blob `5357ed6008c7125503954b2ad1afe6b210ab0970`, guard documental `46548259552` SUCCESS.
- Permiso READY exact3 en `6a88d14d958bad73a16a90b6a99ab1328bc48a1e`, guard READY `46548465787` SUCCESS.
- B6 SHA `71fbd9bec25d785beb51dd5a6612851e9b16062f` con `FARO-UNIT:S4_W05_A3A1C4J2S1B1D2B0B3B1B1_LEGACY_LEDGER_ROUTE3_FIX_DEV`: `fetch_commit` certifica solo tres workflows existentes, una condición `if: contains(github.event.head_commit.message, 'FARO-UNIT:<UNIDAD_ORIGINAL>')` añadida al job de cada uno: S0B0 WAL INTENT, S0B1A lectura WAL, S0B1C2B borrowed PRE. Sin Kotlin, cambios a pasos, preflight, on.push.paths, XML o upload.
- En SHA B6, runs propios `46548646987` S0B0, `46548646965` S0B1A y `46548646982` S0B1C2B: todos **completed SKIPPED**, resultado esperado porque el commit es ROUTE3, no las unidades antiguas.
- Guardia general `46548646973` **completed SUCCESS** para SHA B6.
- Writer fue RELEASED época 2527 antes de CI; B7 consume permiso a BLOCKED y exige RELEASED época 2528 y guardia de cierre SUCCESS.

**Alcance:** los jobs históricos se preservan y siguen ejecutando sus preflight exactos cuando les corresponda su propio FARO-UNIT. No equiparar SKIPPED con prueba JVM, ni una condición job con autenticación a prueba de spoofing. No activar SQL16, Apply, pagos, stock, Auto/Noche, V2 productiva ni G15.

## Próximo
Volver a B3B1B1 J1+INTENT, cuyo B1–B5 original (blob `1ea431cbcd560596107d654d20d3b0324b710c50`) y guard `46543940949` ya son PASS; emitir READY NUEVO exact5 sobre HEAD posterior al routing B7 y su guard. No ejecutar B6 de B3B1B1 antes de preflight y guard. No repetir las suites certificadas salvo regresiones genuinamente impactadas por Ledger/lector. B3B1B2 escaneo exhaustivo después; B3B1B global NO-GO.
