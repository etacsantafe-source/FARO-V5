# FARO V5 — W05-A3A1C4J2S1A · B1–B5 reauditoría adversarial de replay fence y crash

Fecha local: 2026-11-29. Baseline 50bc3881ec1bc008d0d2581cf7e73da8e320aa01. Unidad S4_W05_A3A1C4J2S1A_SQL16_FULL_POINTER_RECOVERY_POLICY_DEV.
**Este documento prevalece sobre la regla incorrecta del B5 inicial. B1–B5 recalibrados; B5 GO acotado SÓLO a policy pura B6, condicionado a guard independiente SUCCESS y nuevo READY exact3. B6/B7 NOT_RUN. No activar SQL16 ni permitir mutaciones.**

## B1 — evidencia nueva y causa del defecto de diseño

- Documento anterior S1A B1–B5 blob 7a1f06b172fc5256b01d4c4268da802bacf5d508: prohibía replayFence=true hasta materialWritesAccepted=true. Esa premisa ES FALSA contra el código vigente y no debe gobernar B6.
- ValidatedGenerationActivation.kt blob b5d7e2f25875e4416ca09f26ed39dce4c999f01f: en HEALTH_VERIFIED ejecuta (1) replayFence.install, (2) projections.reconcile, (3) generationSwitch.markMaterialWritesAccepted y (4) transition COMPLETED. Crash o fallo de projections entre (1) y (3) deja materialWritesAccepted=false CON replayFenceInstalled=true; rollback todavía puede ser elegible por BootstrapTransitionPolicy.previousGenerationMayBeReactivated.
- BootstrapLifecycle.kt blob 80fe95c173b39d32a847cc7b9dac0f87641562e2 permite rollback en SWITCHED/HEALTH_VERIFIED sólo con !accepted. ROLLBACK_PREPARED puede tener seleccionado target n+1 (antes de segundo CAS) o source n+2 (después de segundo CAS y antes de journal advance). Un replay fence del target NO prueba escritura admitida y NO constituye por sí solo motivo para afirmar rollback imposible.
- S0B1C2A policy certificada 16/16 y S0B1C2C testigos PRE/POST 58/58 CI 46324791359, código d9331a8787c703d81d419b6c229083fdec7c25d9. Son pruebas originales ya PASS, NO repetirlas como si fueran unidades nuevas ni tratarlas como admisión S1.
- Criterio falsable: clasificación puramente READ_ONLY de estados recuperables, incluso HEALTH_VERIFIED con fence presente y writes no aceptadas, sin conceder permiso de rollback o Apply. No convertir una clasificación en acción.

## B2 — reutilización y compatibilidad

- Delegar PRE/POST cuando fence=false y accepted=false al Sql16PreSwitchPhasePolicyDev de S0B1C2A (sin editarlo). Manejar explícitamente recuperación de HEALTH_VERIFIED fenced/unaccepted y rollback con fence instalado en la policy nueva.
- Filtrar operationId exacto, kind RESTORE, source/target y selected full pointer (generationId+sequence), expected N+1 para target y N+2 para regreso a origen. No introducir nuevos BootstrapPhase ni modificar coordinador o FileBootstrapJournal.
- V4.4 sólo referencia UX. Cinco stores originales/Reality/Evidence separados, root lease único, offline sin API pagas; preservados W1/W2/W3, S2 y certificados S0 B7.

## B3 — alternativas y fuente primaria

- DESCARTAR 'replay fence == writes accepted': contradice la secuencia real del coordinador y bloquearía startup/recovery tras interrupción.
- DESCARTAR 'replay fence presente == se puede retornar a SQL15': también incorrecto; sólo la combinación de operación/fase/full pointer/!accepted y posterior atestación del runtime permite considerar recuperación.
- DESCARTAR reparar aquí GenerationSwitchCoordinator, FileActiveGenerationPointer o ValidatedGenerationActivation: S1B-D requieren permiso independiente y pruebas con CAS real.
- ADAPTAR policy informativa de snapshots/estados tipados con salida específica para HEALTH_VERIFIED fenced/unaccepted. Durante ROLLBACK_PREPARED y fases rollback ya publicadas permitir clasificar con fence presente pero SIN ejecutar rollback.
- Fuentes externas: SQLite https://www.sqlite.org/wal.html y https://www.sqlite.org/isolation.html — snapshot por conexión, no transacción multi-store; Java https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/atomic/AtomicStampedReference.html — estado+stamp como patrón de ABA; https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/FileLock.html — owner del lock único. Documentación referencial, no copiar implementación ni agregar dependencia.

## B4 — matriz definitiva y tres rutas exactas

Entrada (journal?, operationId, origin full pointer N, target, selected full pointer?, replayFenceInstalled). Puntero destino exacto (target,N+1), rollback source exacto (originID,N+2); N debe soportar ambos avances sin overflow.
- VALIDATED origin N / SWITCH_PREPARED origin N con !accepted && !fence → PRE_WITNESS_REQUIRED (delegar S0A).
- SWITCH_PREPARED target N+1 / SWITCHED target N+1 / HEALTH_VERIFIED target N+1 con !accepted && !fence → POST_WITNESS_REQUIRED (delegar S0A).
- HEALTH_VERIFIED target N+1 con !accepted && fence=true → TARGET_FENCED_UNACCEPTED_RECHECK_REQUIRED. No activa writes, no rollback automático.
- HEALTH_VERIFIED o COMPLETED target N+1 con accepted && fence → TARGET_ACCEPTED_WRITES_NO_ROLLBACK. No concede nuevos writes, sólo señala que rollback está prohibido.
- ROLLBACK_PREPARED target N+1 con !accepted y cualquier valor de fence → ROLLBACK_TARGET_REQUIRES_NEW_WITNESS.
- ROLLBACK_PREPARED source N+2, ROLLED_BACK_POST_SWITCH source N+2, ROLLBACK_VERIFIED source N+2 con !accepted y cualquier valor de fence → ROLLBACK_SOURCE_REQUIRES_NEW_WITNESS.
- Todas las demás combinaciones, incluyendo kind MIGRATION/RESET, journal nulo, operationId ajeno, target/source erróneos, ID igual con sequence distinta, phases PREPARING/STAGED/CLEANUP_PENDING/ABORTED, ACCEPTED en SWITCHED/rollback o ACCEPTED sin replay fence → STOP.
- Solo 3 rutas autorizables: v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/Sql16FullPointerRecoveryPolicyDev.kt; v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/Sql16FullPointerRecoveryPolicyDevTest.kt; .github/workflows/faro-v5-s4-w05-a3a1c4j2s1a-full-pointer-recovery.yml. Compilar JVM dirigida, >=24 casos nuevos de todas las ramas más 16 regression S0B1C2A, verificar XML originales contados y guardar artifact. Ninguna otra ruta funcional.

## B5 — adversarial final / disposición

Exigir casos reales de tabla: crash entre fence.install y markMaterialWritesAccepted (fenced true accepted false), rollback con target todavía elegido, crash tras rollback CAS antes de journal, rollback con fence true, ABA origen/target/rollback, overflow N+2, ACCEPTED true sin fence, KIND distinto y fases no admitidas. Un resultado informativo no es un token ni permiso de ejecución; no consultar/crear otras conexiones, FileLock ni el puntero duradero en S1A. La policy jamás hace CAS, journal mutation, replay install, Apply, rollback, lectura SQLite ni habilita V2.
**B5 GO PARA INTENTAR B6 DEV READ_ONLY** bajo guardia y READY propios exact3 con los criterios corregidos. S1B/S1C/S1D/S1E y A3 global NO-GO hasta nuevas certificaciones.
