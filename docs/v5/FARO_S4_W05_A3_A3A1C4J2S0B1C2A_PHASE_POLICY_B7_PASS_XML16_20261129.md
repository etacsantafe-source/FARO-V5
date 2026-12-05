# FARO V5 — W05 A3A1C4J2S0B1C2A · B7 PASS XML16 · política SQL16 phase-only (DEV)

Fecha 2026-11-29. Rama `work/s3-night-20261102`.
Unidad exacta `S4_W05_A3A1C4J2S0B1C2A_SQL16_PHASE_CLASSIFIER_DEV`.
**B7 PASS SCOPED DEV, sin concesión de autoridad ni switch.**

## B7 — revisión independiente y prueba original
1. S0B1C1 anterior B7 PASS CI `46317223224` XML12/12; checkpoint `b39c81103835637ddf7ed7d0b5e55daa1efbe336` guard `46318003324` SUCCESS. No repetir.
2. S0B1C2 matriz principal B1–B5 `docs/v5/FARO_S4_W05_A3_A3A1C4J2S0B1C2_PHASE_AWARE_PRESWITCH_RECOVERY_B1_B5_20261129.md` blob `2b17e4173bf0e56b84d81b37d5026ab280b581e3`, checkpoint `879d4a93d6930bebd05e16205204df71b5476112`, guard `46318174454` SUCCESS, B5 NO-GO para puerto real. S0B1C2A es una subunidad genuinamente nueva de clasificación pura.
3. S0B1C2A B1–B5 `docs/v5/FARO_S4_W05_A3_A3A1C4J2S0B1C2A_PHASE_POLICY_B1_B5_20261129.md` blob `ee074bb27e06eb1c002e65b24072fb3250c236bc`, commit `df9a9e85d4ae8b4816478b579c4ad36d40cc628f`, guard documental `46318329477` COMPLETED SUCCESS.
4. Permiso exact3 READY `bbaba35d22852ca6d0352a8e2f90d97a6e53484a`, guard `46318485331` COMPLETED SUCCESS. Código B6 `5c6e6b3eacf3f781bb351f9e7be8236a21816834`, tres rutas nuevas: `Sql16PreSwitchPhasePolicyDev.kt`, `Sql16PreSwitchPhasePolicyDevTest.kt`, `.github/workflows/faro-v5-s4-w05-a3a1c4j2s0b1c2a-phase-policy.yml` (commit incluye `FARO-UNIT` exacto). Guardia código `46318610270` COMPLETED SUCCESS contra ese SHA.
5. CI JVM dirigida `46318610472` COMPLETED SUCCESS sobre SHA `5c6e6b3eacf3f781bb351f9e7be8236a21816834`, job `141521231282` COMPLETED SUCCESS. Logs originales verificados: `FARO_PROTOCOL_PREFLIGHT_PASS`, `BUILD SUCCESSFUL in 2m 1s`, `S0B1C2A_PHASE_POLICY_XML_PASS (16, 0, 0, 0)`. El workflow lee XML JUnit real y exige 16 `testcase` únicos con prefijo `c4j2s0b1c2a`. No usar resumen inferido de GitHub.
6. Artifact XML original `15332384713`, nombre `w05-a3a1c4j2s0b1c2a-phase-policy-original-xml` (876 bytes, no expirado al verificarse).
7. Writer CAS B6 RELEASED epoch2393, ref remoto `cc69d262aee4bbc22c507ef455c3acb7ba314c9a`. Para B7 actualizar pointer, consumir permiso a BLOCKED, liberar nuevo writer y verificar guard final sobre nuevo checkpoint.

## Contrato observado y límites
El objeto interno `Sql16PreSwitchPhasePolicyDev` es **puro y fail-closed**: no IO, no SQLite, no root lock, no pointer CAS, no `GenerationPreSwitchAdmissionPort`, no booleano de apertura ACTIVE ni escritor. Recibe journal, operationId, origin SQL15 full pointer, target SQL16, selected full pointer y replay-fence; rechaza fuente/target, kind, operación, `materialWritesAccepted`, replay fence y secuencia incorrectos. Usa el incremento exacto +1 del código real de `FileActiveGenerationPointer.compareAndSet`; la igualdad de generationId sin sequence nunca basta.

La salida **sólo** puede indicar `PRE_POINTER_INSPECTION_REQUIRED`, `POST_POINTER_RUNTIME_WITNESS_REQUIRED` o `STOP`. La clasificación PRE no proporciona testigo previo; POST no proporciona testigo runtime y ningún resultado es persistible como autorización. Las pruebas abarcan VALIDATED, SWITCH_PREPARED antes/después del CAS, SWITCHED, HEALTH_VERIFIED; journal/op/kind/target falsos, ABA de fuente/target, pointer ausente, escritura admitida/fence, fases terminadas, rollback y overflow. Es una prueba de lógica y NO una prueba física de cutover.

**Próximo:** S0B1C2B B1–B5 nueva para atestación PRE_POINTER con lease prestado sin doble adquisición y testigo físico ligado a operación/puntero; S0B1C2C diferente para POST_POINTER, runtime SQL16 seleccionado y recuperación. Después S1 con permisos separados. No repetir S0B1C2A ni cerrar S0B1C2 global por extrapolación.
V2 productiva, SQL16 ACTIVE real, stock real, pagos, S1, Android/G15, Auto/Noche OFF.

**Disposición B7 PASS SCOPED DEV XML16/16**, consumir READY exact3 a BLOCKED, checkpoint, verificar guard final y writer RELEASED.