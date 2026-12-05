# FARO V5 — S4 W05 A3A1C4J2 · S1B1D API de root owner auténtico (B1–B5, NO-GO para código)

Fecha: 2026-11-30 (Argentina). Baseline `559905935ec79fde7a3ee2ac1bc20147f5e554c3`; rama `work/s3-night-20261102`.
Unidad documental: `S4_W05_A3A1C4J2S1B1D_AUTHENTIC_ROOT_OWNER_API_DEV_PREAUDIT`.
**B5 NO-GO para publicar src/main o emitir READY.** El contrato refina la futura operación exacta DEV-only sin levantar S1B1 global, SQL16 ACTIVE ni integraciones host.

## B1 — evidencia comprobada del HEAD y aceptación

- S1B1C B7 caracterización PASS en `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1C_B7_PASS_FILESYSTEM_PROBE_XML5_20261130.md` (blob `9aa14c27da67303ee674938c0c397e3a2497b0ff`), commit test exact2 `46bca5488f9054ee5cab726d0888dee5c9c4a1c1`, guard `46408196014` SUCCESS, CI `46408196222` SUCCESS; XML JUnit original 5/5, artifact 15373182544, XML SHA256 `09196429932b087da6a3c5d9d3eb7f764019772d96ddc99bc419672d5ed2ce64`; guard cierre `46408755127` SUCCESS. **En Linux el ATOMIC_MOVE reemplazó un destino existente.** Es un NO-GO tangible para publicador no-replace basado en esa operación.
- S1B1B contrato `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1B_ROOT_OWNER_CONTRACT_B1_B5_20261130.md` (blob validado en GitHub), S1B1A inventario 285 fuentes y cinco invocaciones CAS ID-only más publisher, S1B0 reproducción ABA/bypass XML23. Sus ensayos no se repiten.
- `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileActiveGenerationPointer.kt`, blob `9b101a489819297ddf70406b990e5e5952de2a7b`: API pública `compareAndSet(expectedGenerationId,targetGenerationId)` valida ID, no `(sequence,generationId)`; `root.toAbsolutePath().normalize()` no equivale a `toRealPath()`. No publicar `compareAndSetExact` sin dueño verificable.
- `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/DurableRecordFiles.kt`, blob `608097f740bcbabf927db13bc18983e74df81c37`: el helper `internal` hace `exists+ATOMIC_MOVE`, admite reemplazo observado y no declara fsync del directorio. No reutilizar ciegamente.
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household16Evidence2DevJournaledCutover.kt`, blob `54a708b51616d2744ae121b65c0e563da8b7e74d`: C4J1 es `internal` con constructor privado; sus campos `root, channel, lease, gate, closedDevHost` son privados. `acquire()` comprueba raíz canonical y archivo lock con `NOFOLLOW_LINKS`, nlink=1, y hace un único `tryLock()`; `requireLive()` prueba canal abierto, lease válido y DEV host cerrado; `guarded()` usa `gate.withQuiescedMaterialWrites`. Sin embargo esta clase **sólo autoriza ticket y journal VALIDATED**, no switch. Un llamador ajeno no puede convertirse automáticamente en su dueño real.
- `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/GenerationSwitchCoordinator.kt` (blob `d6819bf17b5d45a365908257a31b7e2fdd39006f`) contiene tres rutas directas ID-only para switch/rollback/recover; `ActiveGenerationStorageLocator.kt` blob `1cae283898540c1aca167c2574d9721419ba51e3` tiene dos CAS bootstrap null y verifica existencia de lock file, NO posesión de lease. `ValidatedGenerationActivation.kt` blob `b5d7e2f25875e4416ca09f26ed39dce4c999f01f` usa admisión host basada en boolean/id en rutas anteriores.

**Aceptación de S1B1D futura:** publicación exacta (ID y sequence) bajo dueño genuino de raíz con lease único, ticket RESTORE/operationId/target/foreground/gate/phase autenticados, publish no-replace realmente demostrado, readback full, resultado distinto para rechazo previo y estado ambiguo tras posible publicación, y cero nuevos bypass públicos. Debe seguir DEV @TempDir/no-host y NO autorizar SQL16 ACTIVE.

## B2 — comparación V4.4 y compatibilidad

V4.4 no implementa puntero V5 ni CAS root SQL16; usar sólo referencia UX. Reusar las invariantes de C4J1, el tipo `ActiveGenerationPointer`, evidencia de S1B0/S1B1C, `BootstrapJournalPort`, fases `VALIDATED/SWITCH_PREPARED` distinguidas, quiescence y ticket actual. **No duplicar** root owner, no reentrar FileLock y no reabrir S0/S1A/S1B0/S1B1C, W1–W4, A1/A2 ni S2/S3 certificados. Cuidar binarios/consumidores del puerto ID-only mientras S1B2 lo elimina/migra.

## B3 — fuentes externas, alternativas y diseño seleccionado

Fuente primaria Oracle Java21: https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/FileLock.html: locks pueden ser advisory; un lock dentro de JVM no es reentrante. Oracle Files.move Java21: https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/Files.html: `ATOMIC_MOVE` con destino existente es implementation-specific. Oracle StandardOpenOption: https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/StandardOpenOption.html: `CREATE_NEW` atomiza exclusión de nombre, no el contenido duradero de un registro. SQLite WAL: https://www.sqlite.org/wal.html: no extrapolar commit de un archivo a cinco bases. La evidencia real S1B1C del runner pesa más que cualquier supuesto portable.

Alternativas:
- A. Nuevo método público `compareAndSetFull(expectedFull,target,hasLease:Boolean)` **DESCARTAR**: el boolean es falsificable; `read()==expected` con CAS legacy fuera de autoridad deja TOCTOU.
- B. Método que acepte arbitrariamente `FileChannel/FileLock` prestados **DESCARTAR**: `isValid` no demuestra la identidad del root de FARO ni que el emisor sea C4J1. Root lock en canal ajeno podría pasar chequeos.
- C. Reutilizar `DurableRecordDirectory.publish` con `ATOMIC_MOVE` **DESCARTAR** como no-replace demostrado: en el runner reemplazó el destino existente.
- D. Encapsular en el objeto C4J1 dueño real la publicación, manteniendo lease privado y sin segundo lock, y facilitar un componente de Maintenance de CAS exacto sólo bajo autoridad no forjable y root canónico — **ADAPTAR**, pero la frontera entre módulos `store/generation` y `maintenance` exige definir cómo se preserva la autenticidad sin exponer una firma evadible.
- E. Centralizar la adquisición root en tipo de Maintenance **privado/sealed** que es propietario del FileChannel/FileLock y hacer que C4J1 use exactamente esa instancia, en vez de adquirir un segundo lock — **CANDIDATO PREFERIDO PARA ESTUDIAR**. Riesgo: refactor de propietario C4J1 y contratos actuales, no apto para un único commit grande.
- F. Registrar secuencia mediante nombre `CREATE_NEW` más payload/write/fsync y protocolo explícito para pendientes y conflicto — **INVESTIGAR**: permite no-replace de nombre, pero abre estados incompletos; no presupone atomicidad del payload, readback ni fsync directorio.
- G. Mutex JVM/in-memory o SQLite WAL aislado — **DESCARTAR** como CAS del puntero cross-process multi-DB.

No se han auditado las licencias ni implementación de un proyecto open-source externo que resuelva exactamente estas invariantes; no atribuir tal evidencia. Sin API paga.

## B4 — subunidades y superficies, todavía sin READY

1. **S1B1D0 — prueba de autoridad de root, preparación B1–B5 (NEXT):** congelar un contrato **no forjable**: identidad de root real/lock inode, dueño único, `FileChannel/FileLock` privados, lifecycle/close, gate y one-lease-only, compatibilidad con C4J1. Fijar diagrama de dependencia/callers y rutas exactas antes de un nuevo permiso. Evaluar si la autoridad se debe ubicar en Maintenance o migrar C4J1 a objeto Maintenance; no duplicar propietarios.
2. **S1B1D1 — prueba/adversarial test-only:** nueva suite @TempDir (sin src/main), propietarios legítimo/forged/root ajeno, alias/symlink/hardlink, lease revocado, reentrancia JVM, dos procesos, callback adversario y observación FULL pointer. Necesita B1–B5 propios, guard y READY de rutas exactas; no reutilizar READY de S1B1C.
3. **S1B1D2 — implementación API exacta DEV-only:** sólo cuando D0/D1 resuelvan la frontera auténtica del owner, y con nuevo permiso src/main acotado. Verificar ticket C4J1/operationId RESTORE, foreground, journal exactamente `SWITCH_PREPARED` una vez aprobado por unidad de fase S1C, material writes rechazados, no-replace verificado, full readback, overflow y estados ambiguos sin reintento. No conectar a host ni cambiar el puntero real por defecto.
4. **S1B2 — cerrar cinco rutas legacy:** auditar/migrar las dos bootstrap-null y tres switch/rollback/recover, con matriz owners indirectos y regresiones; prueba de bloqueo y compatibilidad de cada ruta. Hasta este cierre, ni un CAS nuevo aislado será prueba de exclusión global.
5. **S1C/S1D/S1E** admisión por operación, transiciones/rollback/recovery y aceptación global separadas. SQL16 ACTIVE y V2 productiva siguen OFF.

## B5 — auditoría adversarial y decisión

**B5 NO-GO para S1B1D B6 / READY** a este SHA: (1) el owner C4J1 no publica puntero y sólo está VALIDATED, (2) ninguna API entre módulos acredita no-forge del lease, (3) los escritores ID-only siguen sin cerco, (4) `ATOMIC_MOVE` reemplaza nombre existente en Linux, (5) `CREATE_NEW` no garantiza registros completos ante crash, (6) fase SWITCH_PREPARED/ticket live aún no autorizados, (7) falta política de directorio fsync/crash y (8) no se probó Android. Un B6 que cambie la API hoy no superaría este B5.

Condiciones negativas de próxima prueba: ID igual con sequence ABA; dueño de lock de otro root; lock path reemplazado; lease inválido/cerrado; proceso ajeno ignora lock; callback de caller que miente; ticket extraño/replay/operación distinta; fase VALIDATED no SWITCH_PREPARED; foreground false; writes gate no quiesced; `Long.MAX_VALUE`; target igual al origen; archivo activo duplicado; crash justo después de publicar y antes del journal; readback inconsistent; listener antes de durable commit; bootstrap null concurrente; recovery idempotente. Todas deben fallar cerradas o dejar estado inequívocamente reconciliable.

**Cierre documental:** B1–B5 de S1B1D completados como **NO-GO**, B6/B7 NOT_RUN, sin cambios funcionales ni pruebas nuevas. Próxima acción concreta S1B1D0: definir y comprobar autoridad compartida no-forjable de root con inventario de frontera Maintenance↔store/generation, no empezar código sin unidad/permisos. V2 productiva, SQL16 ACTIVE, stock real, pagos, Apply, Auto/Noche, G15 OFF.
