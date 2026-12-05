# FARO V5 — S4 W05 A3A1C4J2S0B1C2A · B1–B5 política de fases SQL16 (sólo DEV)

Fecha: 2026-11-29. Rama `work/s3-night-20261102`; base `879d4a93d6930bebd05e16205204df71b5476112`.
Unidad exacta: `S4_W05_A3A1C4J2S0B1C2A_SQL16_PHASE_CLASSIFIER_DEV`.
**B1–B5 PREAUDITADOS**, B6/B7 NOT_RUN. Autorizar código solamente después de guard documental SUCCESS y permiso READY individual exact3. NO SQL16 ACTIVE, `GenerationPreSwitchAdmissionPort` real, pointer CAS, bootstrap switch, writes, S1, Android/G15, productiva, stock, pagos ni Auto/Noche.

## B1 — observación exacta, sin rehacer B7
S0B1C1 B7 PASS original XML12/12, CI `46317223224` SUCCESS, código `1ecc69b869c2bf63cfc3bec7cfca6c39c97ce3a1`, cierre `b39c81103835637ddf7ed7d0b5e55daa1efbe336` guard final `46318003324` SUCCESS, permiso consumido BLOCKED. S0B1C2 B1–B5 en `docs/v5/FARO_S4_W05_A3_A3A1C4J2S0B1C2_PHASE_AWARE_PRESWITCH_RECOVERY_B1_B5_20261129.md` blob `2b17e4173bf0e56b84d81b37d5026ab280b581e3`, checkpoint `879d4a93d6930bebd05e16205204df71b5476112`, guard `46318174454` SUCCESS, B5 NO-GO para puerto real por doble lease y separación PRE/POST.
Fuente actual `BootstrapLifecycle.kt` blob `80fe95c173b39d32a847cc7b9dac0f87641562e2` define `BootstrapJournalEntry(operationId,kind,previous,target,phase,materialWritesAccepted)` y transiciones. `FileActiveGenerationPointer.kt` blob `9b101a489819297ddf70406b990e5e5952de2a7b` incrementa la secuencia en exactamente +1 con `Math.addExact` por `compareAndSet`; comparar sólo generationId deja ventana ABA.
`ValidatedGenerationActivation.kt` blob `b5d7e2f25875e4416ca09f26ed39dce4c999f01f` puede llamar a un booleano `canOpenAsActive` antes y después de CAS; no tiene operación full pointer. Este piloto NO implementa ese booleano y NO toca maintenance ni reglas existentes.

## B2 — compatibilidad
Reusar exclusivamente tipos `MaintenanceOperationId`, `MaintenanceOperationKind.RESTORE`, `BootstrapPhase`, `BootstrapJournalEntry`, `ActiveGenerationPointer`, `StorageGenerationId`, siguiendo contrato de FileActiveGenerationPointer. Nunca mover puntero ni leer/escribir realidad desde el clasificador. V4.4 se mantiene como referencia UX y no se porta. Ninguna unidad ya certificada se reejecuta.

## B3 — opciones y decisión
A) Confiar en `phase` sola => DESCARTAR, no protege operationId, source/target ni full pointer.
B) Aceptar cualquier `selected.generationId == target` => DESCARTAR, no detecta secuencia equivocada / ABA.
C) Producir un enum `PRE_POINTER_INSPECTION_REQUIRED`, `POST_POINTER_RUNTIME_WITNESS_REQUIRED` o `STOP` mediante función pura, con TODOS los inputs explícitos, sin IO: ELEGIR, fail-closed. Nunca devolver `ADMITTED`, `true` o un token re-usable.
D) Enganchar a `GenerationSwitchCoordinator` o publicar atestación durable ahora: DESCARTAR, fuera de scope; B/C posterior con tickets y lease únicos.

## B4 — contrato y rutas exact3
Ruta 1 NUEVA: `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/Sql16PreSwitchPhasePolicyDev.kt`. Objeto `internal` y función `classify(journal,operation,originFullPointer,target,currentPointer,replayFenceInstalled)` de sólo datos. Exige journal no nulo, `operationId` exacto, kind RESTORE, source/target exactos, distinct, `!materialWritesAccepted`, `!replayFenceInstalled`, origin sequence positivo sin overflow.
PRE sólo si phase es `VALIDATED` o `SWITCH_PREPARED` y `currentPointer == originFullPointer`; POST sólo si phase `SWITCH_PREPARED`, `SWITCHED` o `HEALTH_VERIFIED` y `currentPointer == ActiveGenerationPointer(origin.sequence+1,target)`. Toda otra phase (`PREPARING,STAGED,CLEANUP_PENDING,COMPLETED,ROLLBACK_PREPARED,ROLLED_BACK_POST_SWITCH,ROLLBACK_VERIFIED,ABORTED_PRE_SWITCH`) => STOP. PRE/POST indican qué **atestación nueva se requiere**, jamás que una atestación exista.
Ruta 2 NUEVA: `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/Sql16PreSwitchPhasePolicyDevTest.kt`. 16 pruebas JVM explícitas: las 5 transiciones válidas (PRE VALIDATED, PRE SWITCH_PREPARED, POST SWITCH_PREPARED, POST SWITCHED y POST HEALTH_VERIFIED), journal ausente, operación distinta, kind distinto, source/target falsos, secuencia ABA, salto extra, selected id falso, sin pointer, writes/replay fence, rollback/COMPLETED, overflow. No fixture física ni suites históricas.
Ruta 3 NUEVA: `.github/workflows/faro-v5-s4-w05-a3a1c4j2s0b1c2a-phase-policy.yml`: validar parent READY exact3 con guard, JVM dirigida, JUnit XML original exact16, artifact y obligatoriedad B7.

## B5 — controles adversariales
Resultado siempre `*_REQUIRED` o STOP: tests jamás deben interpretar una clasificación como autoridad. Operación o kind incorrectos, pointer nulo, ABA en source y target, fuente y destino idénticos, materialWritesAccepted o replayFenceInstalled, fase terminada, ROLLBACK, overflow => STOP. No tocar `GenerationSwitchCoordinator`, no llamar `GenerationPreSwitchAdmissionPort`, `FileSql16WalIntentLedger.acquire`, `compareAndSet` ni SQLite. Los enums `*_REQUIRED` no son persistibles y futuros adaptadores deben revalidar todos los inputs bajo su propio lease.
Validar código únicamente tras CI exact SHA, XML original limpio y guard; si rojo, RED_FIX de la misma unidad. Android G15 y autorización S1 separadas.
**Disposición:** se puede abrir un permiso READY exact3 *después* de que la guardia documental confirme esta auditoría. No abrir otro tipo de permiso. B6/B7 todavía no ejecutados, writer debe estar RELEASED al cerrar.