# FARO V5 — W05 A3A1C4J2S1A · recuperación full-pointer READ_ONLY, B1–B5

Fecha local 2026-11-29. HEAD auditado 9de8b6027dcbaf6e3666e553710671df66c211fb. Unidad exacta S4_W05_A3A1C4J2S1A_SQL16_FULL_POINTER_RECOVERY_POLICY_DEV.
**B1–B5 preauditados. Disposición: GO limitado para INTENTAR B6 de policy tipada pura, SOLO después de guard documental SUCCESS y READY individual exact3. No SQL16 ACTIVE/CAS de producción ni material writes. B6/B7 NOT_RUN.**

## B1 — evidencia, caso de prueba y criterio binario

- Las pruebas físicas anteriores son S0B1C2C B7 PASS 58/58 XML CI46324791359 SHA d9331a8787c703d81d419b6c229083fdec7c25d9; no repetir. El clasificador Sql16PreSwitchPhasePolicyDev.kt blob b582e3b01dada1ae16647546d17965c31a773fba ya distingue PRE vs POST (VALIDATED, SWITCH_PREPARED, SWITCHED, HEALTH_VERIFIED), pero no rollback, crashed rollback pointer publish, ni accepted-writes en HEALTH_VERIFIED / COMPLETED.
- BootstrapLifecycle.kt blob 80fe95c173b39d32a847cc7b9dac0f87641562e2 define ROLLBACK_PREPARED, ROLLED_BACK_POST_SWITCH, ROLLBACK_VERIFIED, COMPLETED; !materialWritesAccepted necesario para rollback. ValidatedGenerationActivation.kt y GenerationSwitchCoordinator.kt inspeccionados: recuperación de rollback compara solo ID; POSIBLE ABA. No tocar ese código en S1A.
- Criterio B7: clasificador puro debe exigir SQL16 RESTORE mismo operationId, full original (ID, sequence), expected target sequence +1, return source sequence +2, puntero y journal exactos, replayFence coherente, y marcar explícitamente los estados NO_ROLLBACK cuando hay escrituras aceptadas. Debe probar negatives con XML ORIGINAL, sin I/O ni CAS ni puertos de activación.

## B2 — reutilización y comparación

- Reutilizar Sql16PreSwitchPhasePolicyDev.classify para PRE y POST cuando materialWritesAccepted=false y replayFence=false; NO duplicar su matriz de 16 tests ni modificarla.
- Extender SOLO el plano de decisión READ_ONLY para ROLLBACK_PREPARED con puntero SQL16 o SQL15 post-rollback, ROLLED_BACK_POST_SWITCH, ROLLBACK_VERIFIED, HEALTH_VERIFIED con material writes aceptadas y COMPLETED: nunca afirmar activación ni seleccionar un estado writable.
- V4.4 es referencia de experiencia de usuario, no implementación WAL/journal. Preservar W1/W2/W3, S0 B7, S2, owners, Evidence separado de Reality.

## B3 — alternativas reales y elección

- DESCARTAR adaptar el actual booleano GenerationPreSwitchAdmissionPort=true como decisión de S1A: no lleva operationId ni sequence, peligros de ABA.
- DESCARTAR llamar GenerationSwitchCoordinator.recover para clasificar: muta journal/puntero y requiere permiso S1D, imposible como dry-run.
- DESCARTAR usar solo enum de BootstrapPhase o selected.generationId: el avance ABA mantiene ID pero cambia secuencia.
- ADAPTAR una policy Kotlin pura con enum informativo, operación+kind+origin full pointer+target+selected full pointer+replayFence+accepted flags; delegar primeras fases al clasificador certificado S0B1C2A. No introduce dependencia de red, APIs pagas ni librerías.
- Fuentes primarias: https://www.sqlite.org/wal.html y https://www.sqlite.org/isolation.html (snapshot WAL por conexión no es commit multi-store); https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/atomic/AtomicStampedReference.html (comparación estado+stamp). Usar como referencia conceptual, NO copiar implementación.

## B4 — contrato tipado, exactamente tres rutas funcionales autorizables

1. v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/Sql16FullPointerRecoveryPolicyDev.kt (NUEVA): classify(journal,operation,origin,target,selected,replayFenceInstalled) devuelve SOLO STOP, PRE_WITNESS_REQUIRED, POST_WITNESS_REQUIRED, ROLLBACK_PENDING_TARGET_WITNESS, ROLLBACK_PUBLISHED_SOURCE_WITNESS o TARGET_WRITES_ALREADY_ACCEPTED_NO_ROLLBACK. No efectos secundarios. Para PRE/POST sin writes/replay delegar a S0B1C2A; si accepted=true sólo para HEALTH_VERIFIED o COMPLETED con replay fence instalado y selected target origin.sequence+1; rollback imposible.
2. v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/Sql16FullPointerRecoveryPolicyDevTest.kt (NUEVA): JUnit pure with >=20 asserts/cases, evaluar fases admitidas, crash entre pointer publish/journal advance, rollback tras publish pre-journal, ABA source/target, overflow, operación/canal ajeno, accepted/replay inconsistentes, todos los demás estados STOP. No @TempDir ni SQLite porque no hay I/O (suites físicas S0B1C2C ya certificadas).
3. .github/workflows/faro-v5-s4-w05-a3a1c4j2s1a-full-pointer-recovery.yml (NUEVA): parent READY exact3, preflight, Java21/Gradle JVM :store:generation:test dirigido a suite nueva y S0B1C2A16; verificar XML originales exactos + artifact. No activar Android/G15.

No alterar archivos existentes, protocolo ni el writer desde el workflow. Si la compilación exige editar cuarta ruta, STOP y reauditar B1–B5+permiso.

## B5 — prueba adversarial / disposición

STOP para SQL16 activation/cutover/rollback/Apply, fotos físicas o permisos productivos. Policy informativa no sustituye CAS full-pointer ni owner root; ningún resultado es token, true boolean ni estado writable. Pruebas negativas obligatorias: n origin en source, n+1 target, n+2 source rollback y cualquier n distinto = STOP; !accepted en rollback; replayFence false hasta accepted true; accepted=true sólo HEALTH_VERIFIED/COMPLETED; foreign operation/source/target/RESET/MIGRATION; journal ausente/pointer ausente/Long overflow. ROLLBACK_PREPARED con target obliga un witness nuevo, no rollback automático; source n+2 obliga verificar antiguo runtime. ROLLED_BACK_POST_SWITCH/VERIFIED no otorga activación.
**B5 GO solamente para intentar B6 del clasificador sin side effects** tras documento guard SUCCESS y READY exact3. B7 final requiere CI exact SHA y XML original (no inferir PASS). A3 global S1B-E OPEN. 
