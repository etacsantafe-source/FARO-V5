# FARO V5 — W05-A3A1C4J2S1 · activación y recuperación SQL16, auditoría B1–B5

Fecha local 2026-11-29; rama work/s3-night-20261102; HEAD revisado: 9de8b6027dcbaf6e3666e553710671df66c211fb.
**Estado: B1–B5 globales DOCUMENTADOS; NO-GO para activación, cutover, rollback, replay fence, Apply y S1 global. Sin permiso READY global.**

## B1 — evidencia y brecha

- S0B1C2C B7 PASS scoped DEV en código d9331a8787c703d81d419b6c229083fdec7c25d9, CI 46324791359 SUCCESS, XML original 58/58; guard 46324791175 SUCCESS y cierre checkpoint 9de8b6027dcbaf6e3666e553710671df66c211fb con guard 46325391118 SUCCESS; writer RELEASED epoch2410. PRE S0B1C2B y policy S0B1C2A también cerrados. NO repetir.
- FileActiveGenerationPointer.kt blob 9b101a489819297ddf70406b990e5e5952de2a7b: ActiveGenerationPointer (generationId, sequence), pero ActiveGenerationPointerPort.compareAndSet toma sólo expectedGenerationId; DurableRecordDirectory.publish no dispone de CAS interproceso autónomo: la serialización debe venir del único owner de root lock.
- GenerationSwitchCoordinator.kt blob d6819bf17b5d45a365908257a31b7e2fdd39006f: switch/recover/rollback y varios estados verifican sólo generationId. Un mismo ID tras avance ABA de sequence podría admitirse indebidamente.
- ValidatedGenerationActivation.kt blob b5d7e2f25875e4416ca09f26ed39dce4c999f01f: GenerationPreSwitchAdmissionPort.canOpenAsActive(kind,targetId) es booleano sin operationId/full pointer; su flujo puede instalar replay fence, aceptar escrituras y ejecutar rollback: NO conectar testigos de S0 sin rediseño.
- BootstrapLifecycle.kt blob 80fe95c173b39d32a847cc7b9dac0f87641562e2: HEALTH_VERIFIED puede tener materialWritesAccepted=true antes de COMPLETED tras crash; la recuperación no debe hacer rollback en ese caso. ROLLBACK_PREPARED puede coexistir con puntero todavía SQL16 o ya devuelto a SQL15.
- FileSql16WalIntentLedger.observeCanonicalWithBorrowedRootLeaseDevOnly: conserva PRE y sólo inspecciona WAL bajo root lease; POST de S0B1C2C usa ticket V13/INTENT/recibo y C1 originales, pero ninguno produce un grant reutilizable de activación.
- Riesgo adicional: DurableRecordDirectory.publish utiliza comprobación de existencia antes de ATOMIC_MOVE; no demostrar atomicidad entre writers no cooperantes. Requerir owner único/root CAS antes de habilitar una publicación de puntero.

## B2 — reutilización y V4.4

Reusar un único writer/root lock, J1 ticket original, operationId, SQL15 full pointer de origen, SQL16 target, S0B1C2A clasificación, S0B1C2B PRE, S0B1C2C POST, cinco stores Kitchen, WAL-aware y journal durable; respetar Evidence != Reality. V4.4 sólo guía UX y NO tiene autoridad para código WAL/SQL16. W1/W2/W3, S1/S2 previos y A2E no se reabren. Android DEV aislado, sin Internet/API pagas, V2 productiva/stock real/pagos/Auto-Noche OFF.

## B3 — fuentes externas y opciones

Fuentes primarias: https://www.sqlite.org/wal.html ; https://www.sqlite.org/isolation.html ; https://www.sqlite.org/walformat.html ; https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/FileLock.html ; https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/atomic/AtomicStampedReference.html .
- RECHAZAR confiar solo en ID generation o en bool de admisión; operación/sequence son parte de la identidad.
- RECHAZAR un segundo FileLock sobre finance9-dev-root.lock o interpretar sólo un snapshot WAL como atomicidad de cinco DB.
- RECHAZAR permitir rollback tras materialWritesAccepted, aceptar recibo PRE como POST, o usar callbacks/fences true fingidos.
- ADAPTAR el patrón stamped CAS + journal fase-aware con owner raíz único y una máquina de estado fail-closed acotada a SQL16 RESTORE. NO introducir dependencia nueva ni copiar código de Java o SQLite.
- Plan incremental: S1A policy pura sin mutación; S1B full-pointer CAS bajo autoridad raíz con test real; S1C vincular PRE/POST a operationId y puertos; S1D start/recover/rollback físico DEV aislado; S1E aceptación global dirigida con XML/APK según ruta. Cada subunidad requiere B1–B5/guard/READY y B7 propios.

## B4 — matriz y orden de dependencias

1. **S1A** policy READ_ONLY de identidad/recuperación full pointer SQL16 y fases rollback/accepted writes, sin CAS ni nuevos permisos; diseño independiente en FARO_S4_W05_A3_A3A1C4J2S1A_FULL_POINTER_RECOVERY_POLICY_B1_B5_20261129.md.
2. **S1B** primitive full-pointer CAS bajo ROOT lease auténtico; no basta leer ID o aceptar un fake lease, y no debe reemplazar compareAndSet legado antes de pruebas de regresión.
3. **S1C** admisión ligada a operación/fase/root/FOREGRND y witness efímero PRE vs POST; reemplazar adaptador booleano únicamente en host SQL16, sin ampliar otros módulos.
4. **S1D** orchestrator DEV de start/recover/rollback con fault injection en edges pointer/journal, recuperación idempotente y prohibición de rollback cuando accepted writes.
5. **S1E** aceptación global S1, FBS2v13/SQL16 rutas reales y regresiones, Android API35/APK si alcanzadas; G15 físico NO_RUN hasta campaña humana.
Todos los casos que alteren puntero/journal requieren autorización propia y pruebas físicas de fallo.

## B5 — adversarial y disposición

Atacar ABA origen/target/rollback, sequence overflow, operationId ajeno, revocación de owner/foreground, lock falso/reentrante, sidecars WAL materiales, recibo/ticket inválido, crash después de pointer CAS y antes de journal, HEALTH_VERIFIED con writes accepted, rollback antes/después de writes y apertura/cierre de 5 SQLite. NO activar SQL16, Apply ni producción por el PASS de un testigo read-only.
**GLOBAL S1 NO-GO.** Sólo la primera etapa S1A puede avanzar con B1–B5 separados. Sin permiso global ni ejecución B6/B7 de S1B-E.
