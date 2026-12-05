# FARO V5 · P1 G1B1 · Core DEV verified close — test gate deadlock RED_FIX

B6 inicial `8a2e1a0f4cdcd2810ffd98c3e42f91b33e093c86`; guardia de código `46837958902` SUCCESS. CI dirigida `46837959139` lanzada, **sin XML certificado al publicar esta corrección**. Esta auditoría **no afirma fallo concluso ni B7 PASS**; detectó por revisión una prueba capaz de bloquear la CI.

## B1 — Diagnóstico reproducible por lectura de fuente
- El test nuevo `uncertainRealityTransactionCloseRetainsCoreRootLeaseAgainstAnotherHost` llama `session.close()` DESDE `graph.reality.run { ... }`.
- `RealityStore.run` encapsula el bloque en `materialWriteGate.withMaterialWrite`, cuyo `SingleProcessMaterialWriteGate` usa `ReentrantReadWriteLock.readLock()`. `Session.close()` necesita `gate.withQuiescedMaterialWrites`, que intenta `writeLock()` del MISMO gate/hilo. Read→Write upgrade de `ReentrantReadWriteLock` no es válido: el caso puede permanecer bloqueado sin evaluar la semántica de close. No atribuir esta condición al producto.
- El código de Core y Finance9 de la unidad B6 tiene guardia SUCCESS; la prueba es incorrecta para caracterizar close incierto bajo una autoridad que justamente quiesce todo escritor.

## B2 — Alternativas y reutilización
- Concurrencia real de otro thread sosteniendo material READ tampoco fuerza cierre incierto: Core debe aguardar a quiescence, y por diseño el close ocurre tras terminar la transacción. No manipular gate para simular un write ilegítimo.
- Para prueba NEGATIVA del error de destructor ya tipado, el mismo `RealityStore.close()` admite falla ante `activeTransactionId != null`. Inyectar por reflexión **sólo en el fixture JVM**, sin abrir una transacción nativa ni tomar material READ: poner ese marker tipado antes de `session.close()`; el cierre falla, se propaga `StoreCloseUnverified` y la raíz debería quedar en cuarentena. La vía no certifica una transacción concurrente REAL, sólo la reacción ante close incierto.
- Reusar siete pruebas Core anteriores, dos de caracterización y diez de Authority; el cambio no requiere código funcional nuevo ni ampliar los permisos productivos.

## B3 — Corrección delimitada y descarte adversarial
- Reemplazar **sólo** el cuerpo del test negativo con inyección de `activeTransactionId` mediante reflexión de Kotlin/JVM, y marcar expresamente el fallo artificial. Verificar que el marker no deja material gate READ ni WRITE adquirido.
- Ajustar el workflow dedicado para preflight exacto de dos archivos RED_FIX y mantener las tres suites, XML 9/2/10 con captura original y SHA; cualquier otra modificación = STOP.
- Descarta prueba de snapshot real, API35 emulador, ampliación de transporte, release de lease cuarantinado por timeout o habilitación SQL16 ACTIVE.

## B4 — Permiso RED_FIX exact2, CI y evidencia requerida
Unidad **misma** `S4_W05_A3_P1_G1B1_CORE_DEV_SHARED_LEASE_CLOSE_DEV`.
1. `v5/app/src/testV2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevRootLeaseTest.kt`
2. `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-core-shared-close.yml`

Preflight sobre parent READY RED_FIX separado; ejecutar `:app:testV2CoreDevUnitTest` dirigido; preservar 9/9, 2/2, 10/10 originales, sin errores ni omitidas, guard B6 SUCCESS y B7 posterior.

## B5 — Disposición
**GO condicional exclusivamente al RED_FIX de prueba y workflow exact2** después de guardia documental SUCCESS y permiso independiente. El código de producto `8a2e1a0f` NO se modifica en este paquete. Si falla el test sintético por otro motivo, registrar el error real y cerrar RED_FIX sin declarar PASS. No crear segundo writer ni usar `main`.
NO-GO global G1B, P1, G2–G5, Core Android API35 integral, Household y selector. SQL16 ACTIVE, V2 productiva, Apply, pagos, stock real y Auto/Noche OFF.

## B7 — RED_FIX de la ejecución inicial
Guardia funcional `46837958902` SUCCESS. CI original `46837959139` estaba en ejecución al constatarse la promoción READ→WRITE inválida; no había XML auténtico de las tres suites. **B7 NO aprobado**. Se requiere reejecución íntegra tras corregir el test; prohibido atribuir PASS a lo que no se ha ejecutado. El writer se libera antes de toda CI.
