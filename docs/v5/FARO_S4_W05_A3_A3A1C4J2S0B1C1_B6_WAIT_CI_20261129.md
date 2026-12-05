# FARO V5 — W05 A3A1C4J2S0B1C1 · B6 COMMITTED / WAIT_CI

Fecha local: 2026-11-29. Rama `work/s3-night-20261102`.
Unidad: `S4_W05_A3A1C4J2S0B1C1_SQL16_ACTIVE_COMPAT_READ_PROFILE_DEV`.
**NO DECLARAR B7 PASS mientras CI siga queued/running o falte XML original.**

## Estado real verificado
- S0B1C0 B7 PASS original 12/12, checkpoint de partida `92e2c1770b52d1eba4aad0417de5370110002191`. No repetir.
- S0B1C1 B1–B5 `docs/v5/FARO_S4_W05_A3_A3A1C4J2S0B1C1_ACTIVE16_READER_DRYRUN_B1_B5_20261129.md` blob `cd8b44c2cf8985e2ff2ccd34c91524a14f4cf539`; commit `f7dbbc48d4b7b0b68b06a9e43aafb642b0950951`; guard `46316934696` SUCCESS.
- Permiso exact5 READY: `8b94e2398b4f34fd9660d7fa44e7b1aa1e65c8ca`; guard `46317121288` SUCCESS.
- B6 implementado en SHA `1ecc69b869c2bf63cfc3bec7cfca6c39c97ce3a1`, con `FARO-UNIT` exacto y cinco rutas autorizadas. Guardia obligatoria de código `46317222968` COMPLETED SUCCESS, con 14 casos del protocolo y preflight OK.
- CI dirigida `46317223224`, misma SHA B6: en revisión de este handoff **QUEUED / NOT VERIFIED**, conclusion null. Los tests previstos son `FaroV5Household16ActiveCompatibleReaderTest` (12 JVM), XML real y artifact del workflow `faro-v5-s4-w05-a3a1c4j2s0b1c1-active-compatible-reader.yml`.
- Writer CAS tras commit B6 `RELEASED`, epoch 2387, ref `6f742e190f19ec97f12a3a139a19a73205f97253`. No retener writer durante CI.

## Prohibiciones durante WAIT_CI
No repetir S0A/S0B0/S0B1A/S0B1B/S0B1C0, ni B1–B5 de S0B1C1. No cambiar permiso a BLOCKED hasta B7 verdadero. No agregar código funcional adicional antes de B7 o RED_FIX documentado, ni autorizar `GenerationPreSwitchAdmissionPort`, `SWITCH_PREPARED`, CAS de puntero, SQL16 ACTIVE real, stock, pagos, V2 productiva, Auto/Noche ni main/V4.4.

## Próxima acción automática del chat **solo cuando el usuario diga Continuamos**
1. Releer HEAD exacto, writer remote CAS, permiso, puntero y `AGENTS.md`.
2. Consultar runs `46317223224` y `46317222968` contra el **mismo SHA B6**.
3. Si CI SUCCESS: inspeccionar job logs (`BUILD SUCCESSFUL`, marcador `S0B1C1_ACTIVE_COMPATIBLE_READ_XML_PASS (12,0,0,0)`) y artifact XML original no expirado; hacer B7 independiente, consumir READY a BLOCKED, checkpoint, guard final, writer RELEASED.
4. Si FAILURE: extraer error real, clasificar RED_FIX de **esta misma unidad**, auditar B2/B3/B5 necesario y solicitar nueva autorización exacta antes de otro código. No inventar PASS ni repetir suites certificadas.
5. Si QUEUED/RUNNING: READ_ONLY o adelantar auditorías independientes, writer RELEASED; no afirmar que finalizó.

Esta pieza es handoff documental, no PASS funcional y no habilita escribir sin writer.