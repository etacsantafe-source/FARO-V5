# FARO V5 — W05 A3A1C4J2S0B1C2 · B1–B5 fase, identidad y recuperación preSwitch SQL16

Fecha local 2026-11-29. Rama `work/s3-night-20261102`. Base revisada `b39c81103835637ddf7ed7d0b5e55daa1efbe336`.
Unidad conceptual `S4_W05_A3A1C4J2S0B1C2_SQL16_OPERATION_BOUND_PRESWITCH_RECOVERY_DEV`.
**Sólo B1–B5 documental. B6/B7 NOT_RUN. NO-GO, no READY ni rutas funcionales congeladas.** Es un contrato nuevo posterior a S0B1C1, NO repetición de S0B1C0/S0B1C1.
SQL16 ACTIVE real, pointer CAS, `SWITCH_PREPARED`, pagos, stock real, V2 productiva y Auto/Noche se mantienen OFF.

## B1 — evidencia y problema técnico preciso
- S0B1C0 B7 PASS scoped: código `bd04d1d14229643dbd1b5a56cf40e175be5ad6a6`, JVM `46306269123` 12/12.
- S0B1C1 B7 **documentado** en checkpoint `b39c81103835637ddf7ed7d0b5e55daa1efbe336`; código `1ecc69b869c2bf63cfc3bec7cfca6c39c97ce3a1`, CI `46317223224` SUCCESS y XML12/12 original (artifact `15332497327`), guard código `46317222968` SUCCESS; la guardia final del checkpoint se verifica por separado, no inferir PASS sin resultado.
- `ValidatedGenerationActivation.kt` blob `b5d7e2f25875e4416ca09f26ed39dce4c999f01f`: `GenerationPreSwitchAdmissionPort.canOpenAsActive(kind,targetId)` es un booleano SIN operationId ni puntero completo. El coordinador invoca `hostCanOpen(entry)` en `VALIDATED`, `SWITCH_PREPARED` antes de CAS, `HEALTH_VERIFIED`, `COMPLETED` y recuperación. Su `GenerationSwitchCoordinator.recover()` compara sólo generationId en varias ramas; la secuencia ABA necesita prueba adicional ligada al ticket.
- `FileSql16WalIntentLedger.kt` blob `ee95c0de1b3e04ae196153a358598d752bc46df0` exige que el puntero **original SQL15 generationId+sequence** siga elegido y que J1/INTENT/recibo/cinco archivos sean los originales. Esta verificación deja de ser válida **inmediatamente después del pointer CAS a SQL16**, por diseño.
- `FaroV5Household16Evidence2DevJournaledCutover.kt` blob `dc76380e38ec8d779a265bcf57ca2f5d5234e286` ofrece `authorize/inspectPrepared` VALIDATED, todavía NO `start/recover` SQL16. Admite un único root lease `finance9-dev-root.lock`. `FileSql16WalIntentLedger.acquire` y C4J1 `acquire` usan el MISMO archivo root; llamar a cualquiera de estas APIs dentro de otro owner que ya retuvo el mismo lease resulta en `OverlappingFileLockException`, no en anidamiento seguro.
- `RealityStore.kt` y `FaroV5GenerationStoreGraph.kt` ya incorporan lectura ACTIVE-compatible SQL16 DEV-only sin `immutable=1`, pero una sesión read-only con SQL15 aún elegido NO implica autorización real de cambio de generación o recuperación.
- Resultado: conectar el enum DEV-only directamente al booleano del coordinador permitiría una autorización **obsoleta** o crearía un deadlock/fallo por doble lease; después de CAS, intentar volver a autenticar el mismo recibo previo fallaría legítimamente y bloquearía `HEALTH_VERIFIED`, induciendo rollback incluso sin escrituras.

## B2 — comparación y reutilización
Conservar el protocolo FARO V5 J1/Ticket original, SQL15 COMPLETED, INTENT S0B0, recibo físico S0B1B, operaciones S0B1C0/C1, `BootstrapJournalEntry`, `FileActiveGenerationPointer` full ID+sequence, `GenerationSwitchCoordinator`, `FileGenerationReplayFence`, quiescence y `ActiveSqlitePreflight`. No portar SQLite desde V4.4; referencia V4.4 sólo UX. No reabrir W1/W2/W3, S0A ni B7 anteriores. Evidence y Reality separados.

## B3 — alternativas verificadas y elección
1. Adaptador global `canOpenAsActive=true` si existe el recibo S0B1B: **DESCARTAR** (carece de operación, lease y fase).
2. Hacer `FileSql16WalIntentLedger.acquire` desde dentro del corte C4J1 que ya sostiene `finance9-dev-root.lock`: **DESCARTAR**, doble lease no reentrante.
3. Usar el mismo ticket SQL15 en `HEALTH_VERIFIED` una vez elegido SQL16: **DESCARTAR**, precondición del ledger falla correctamente.
4. Rediseño fase-aware con **dos atestaciones distintas**: (i) PRE_POINTER, autenticada con full SQL15 pointer, operationId, recibo S0B1B, host ACTIVE-compatible y lease prestado una sola vez; (ii) POST_POINTER, certificado fresco ligado a full SQL16 pointer, journal `SWITCHED/HEALTH_VERIFIED`, mismo ticket origen y prueba de runtime abierto bajo otro fence; **ADAPTAR CONDICIONAL**, necesita separar permisos y pruebas.
5. Tercera vía: introducir política tipada independiente que **sólo clasifique y rechace** combinaciones de fases/punteros/operationId, sin leer DB, cambiar pointer ni devolver autorización TRUE; luego atestaciones físicas y S1 en unidades independientes. **PREFERIR** como primer delta B6 de bajo riesgo si es necesario, sin declarar READY antes de congelar rutas.

Fuentes primarias técnicas: `https://www.sqlite.org/wal.html`, `https://www.sqlite.org/walformat.html` y código de repositorio citado. La lectura WAL read-only NO concede atomicidad entre cinco DB ni sustituye verificación del journal.

## B4 — secuencia candidata (NO congelada)
**S0B1C2A**: matriz de decisiones pura y fail-closed (phase, operation, kind, origin full pointer, target id, selected full pointer, `materialWritesAccepted`, replay fence). Devuelve discriminante tipado PRE_POINTER_READY_TO_INSPECT / POST_POINTER_REQUIRES_RUNTIME_WITNESS / STOP; jamás `canOpenAsActive=true` ni `GenerationActivationResult.Activated`. Probar `VALIDATED`, `SWITCH_PREPARED` con puntero SQL15 / puntero SQL16, `SWITCHED`, `HEALTH_VERIFIED`, `COMPLETED`, `ROLLBACK_PREPARED`, secuencia ABA, operación extraña y carreras sin escrituras.
**S0B1C2B**: integrar PRE_POINTER real con root lease PASADO del único owner (no reacquire), verificar J1/INTENT/recibo bajo misma quiescence y host ACTIVE-compatible con cinco DB, devolver atestación efímera no guardable, confirmar foreground y pointer justo antes de CAS.
**S0B1C2C**: perfil POST_POINTER auténtico completamente separado del recibo preSwitch original, incluidas identidad full SQL16 pointer, journal en fase exacta, runtime health y escritura todavía cerrada. Debe probar reanudación tras crash **después de publicación del puntero pero antes de journal SWitched**, y no reabrir material writes en estado ambiguo.
**S1 posterior**: un permiso nuevo para `start/recover/rollback` real, `GenerationPreSwitchAdmissionPort` ligado por instancia a operationId + full pointer, protecciones de `SWITCH_PREPARED`, `HEALTH_VERIFIED`, rollback sólo si `materialWritesAccepted=false`, no rollback después de escritura. No hacer `switch` en S0B1C2A/B/C.

Rutas a AUDITAR antes de cualquier READY: `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/ValidatedGenerationActivation.kt`, `GenerationSwitchCoordinator.kt`, `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household16Evidence2DevJournaledCutover.kt`, `FaroV5GenerationStoreGraph.kt`, `FileSql16WalPhysicalVerificationReceiptDev.kt`, tests J1/C1 propios y workflow dirigido. No incluir todas automáticamente: cada subunidad congela rutas exactas y obtiene permiso B1–B5+guard.

## B5 — auditoría adversarial, disposición
Exigir nueva fixture **real** para cada fase (no mock del booleano), incluido crash después de pointer CAS antes de journal, pointer away/back a mismo generationId con sequence distinta, selección SQL16 después de crash, operación/ticket foráneos, lease ocupado / anidado, owner revocado, foreground revocado, material gate abierto, WAL with committed frames, cinco bases y Kitchen, recibo corrupto, replay fence indebido y rollback tras materialWritesAccepted.
NO puede probarse POST_POINTER usando el mismo S0B1B receipt que exige SQL15 activo. No aceptar apertura ACTIVE-compatible DEV como atestación de runtime ACTIVE seleccionado.
**B5 NO-GO actual:** S0B1C2 documentado y descompuesto, sin B6 funcional, sin READY; primero cerrar diseño mínimo S0B1C2A con rutas y fixture exactas y guardia independiente. El bloqueo principal de admisión/recuperación permanece vigente; no activar S1/SQL16.

Estado documental al cierre de la preauditoría: S0B1C2 B1–B5 preparados, no ejecutados B6/B7, no XML JVM nuevo y Android/G15 NOT_RUN.