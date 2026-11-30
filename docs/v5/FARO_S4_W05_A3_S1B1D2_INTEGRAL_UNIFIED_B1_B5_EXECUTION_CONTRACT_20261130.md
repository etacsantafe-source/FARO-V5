# FARO V5 — W05-A3 / S1B1D2: CONTRATO INTEGRAL B1–B5, árbol y secuencia de salida

Fecha: 2026-11-30. Repo: `etacsantafe-source/FARO-V5`. Rama: `work/s3-night-20261102`. HEAD fuente: `bb1ffc7d21ef8a8c5dfa956dc6f1a3a272880094`.
**Alcance deliberadamente integral:** D2B0 lectura no mutante; D2B1 migración C4J1 hacia dueño Maintenance; D2B2 fronteras/recuperación; dependencias posteriores S1B1, S1B2, S1C–S1E, y salida hacia A3A2–A3D. Esta es la **única hoja de ruta de decisiones** de esta cadena, con referencias a auditorías detalladas históricas; NO sustituye sus evidencias ni crea permiso global.

**B5 INTEGRAL: NO-GO para B6 funcional conjunto, READY global, SQL16 ACTIVE, cutover, Apply y producción. B1–B5 de arquitectura completados; NO se ejecutó B6/B7 en este checkpoint.** El próximo trabajo debe ser por delta de rutas exactas; NO rehacer investigaciones, matrices ni suites sin una contradicción explícita del HEAD.

## B1 — estado auditado y registro único de pruebas

Evidencia consolidada desde los documentos y fuentes `src/main` de `maintenance` y `store/generation`:
- C4J1 `FaroV5Household16Evidence2DevJournaledCutover.kt`: ticket SQL16/journal RESTORE hasta `VALIDATED`, no publica ACTIVE. B7 DEV XML8 histórico; mantiene canal/FileLock crudos y puente PRE a `FileSql16WalIntentLedger`. **No cambiar su fase por inferencia**.
- S0B1C2C PRE/POST postpointer: B7 58/58 histórico; no es permiso para CAS. S1A full-pointer policy B7 56/56; S1B0 caracterización legacy CAS B7 23/23 que demostró ABA/stale. No repetir.
- D2A owner Maintenance dormido `FileSql16DevRootLeaseOwner.kt`: B7 XML5, código blob `060a5c55af8b9921c4ab98bb2ce3bdf3234ee2d4`; un FileLock retenido con chequeo de pathname e inode observados, NO API PRE/POST, NO puntero ni CAS. Owner distinto del que usa C4J1.
- D2B0A B7 XML3 caracteriza constructores que crean directorios / lock aun al pensar en lectura.
- D2B0B1 B7 XML3 confirma invariancia de entradas en árbol PREEXISTENTE, no garantía si falta raíz o un ancestro cambia.
- D2B0B2A B7 XML3 confirma dos defectos en `FileGenerationReplayFence.isInstalled`: crea `bootstrap/replay-fences` cuando falta y atraviesa `bootstrap` symlink. Código **sigue con defecto en src/main**.
- D2B0B2B1 **B7 4/4 PASS Linux JDK21**; código `471a98d16b92ad70ca978fff9e0cbabbdbddf222`, CI `46440088943` SUCCESS, original XML SHA256 `5b47b96397021fe53d259b97ac56e17328c443bcfc4b68c5e2c982eca85b375f`; final document `FARO_S4_W05_A3_A3A1C4J2S1B1D2B0B2B1_B7_PASS_LINUX_SDS_XML4_20261130.md`, guard cierre de último puntero confirmado `46441072661`. Demuestra **solo** operaciones relativas a descriptor en Linux y cuatro adversariales sintéticos. **No** es compatibilidad Android ni lector FARO real.
- `FileSql16WalIntentLedger.kt` blob `8133a14a31cd7ab8e6291425ae688fdd8dd81862`: `pointer/layout/journal/records` inicializan estructuras por transitividad `DurableRecordDirectory`; `requireBacking` invoca replay fence. Se requiere trazar TODOS los constructores usados en PRE/POST antes de sostener read-only estructural.
- `DurableRecordFiles.kt` blob `608097f740bcbabf927db13bc18983e74df81c37`: `createDirectories` en constructor, `readLatest` por Path con posible carrera, `publish` no equivale por sí solo a no-replace CAS.
- `FileActiveGenerationPointer` + `GenerationSwitchCoordinator` + bootstrap y recuperación conservan **cinco vías ID-only** inventariadas en `FARO_S4_W05_A3_A3A1C4J2S1B1A_ACTIVE_POINTER_WRITER_INVENTORY_B1_B5_20261130.md`; dos bootstrap-null y tres switch/rollback/recover. `finance9-dev-root.lock` como archivo presente NO acredita por sí solo un `FileLock` vivo. Ningún CAS global demostrado.
- La última rama observada antes de este documento: HEAD `bb1ffc7d21ef8a8c5dfa956dc6f1a3a272880094`, permiso `BLOCKED` consumido para D2B0B2B1, writer global `RELEASED` epoch 2487. No heredar READY.

**Preguntas binarias para SALIDA S1:** ¿PRE/POST reales sólo leen sin mkdir/CREATE?, ¿hay único owner verificable de root?, ¿un caller externo puede falsificar lease, callback, ticket, journal/fase o puntero full?, ¿alguna vía legacy ID-only publica fuera de ese owner?, ¿crash/ABA/revocation reintenta sin doble Apply/rollback inseguro?, ¿Android abre físicamente cinco bases en WAL correcto? Cualquier NO o NOT_VERIFIED mantiene NO-GO.

## B2 — comparación y reutilización: una sola arquitectura, cero trabajo repetido

V4.4 es referencia de UX Cocina, NO de root lease, SQL16, WAL o CAS. Reutilizar contratos V5: `ActiveGenerationPointer(sequence,generationId)`; ticket J1 RESTORE + INTENT; `BootstrapJournal` y estados `VALIDATED`, `SWITCH_PREPARED`, `HEALTH_VERIFIED`, `COMPLETED`; `SingleProcessMaterialWriteGate`; `FileSql16DevRootLeaseOwner`; codificador durable; lectores tipados; cinco stores; Evidence separado de Reality; snapshot V13 y recibos originales. No introducir un segundo owner, un segundo INTENT, callback de autoridad genérico o una nueva ruta de CAS.

**Reutilizar como referencia, SIN reejecutar:** D2A XML5, D2B0A XML3, D2B0B1 XML3, D2B0B2A XML3, D2B0B2B1 XML4; S1B0 XML23, S1A XML56, S0B1C2B/C, C4J1 XML8, W1–W4 y A3A0/A3A1C certificados. Sólo pruebas impactadas por cambios reales o verdaderamente nuevas.

## B3 — alternativas técnicas y decisión integrada

Fuentes externas primarias contrastadas 2026-11-30:
- Java 21 `SecureDirectoryStream`: https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/SecureDirectoryStream.html — **ADAPTAR**, lectura relativa a directorio anclado y `NOFOLLOW_LINKS`; depende del provider. D2B0B2B1 Linux/JDK21 lo caracterizó; no asumir soporte en G15.
- Java 21 `FileLock`: https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/FileLock.html — **USAR** para exclusión entre participantes cooperativos y sólo dentro de owner único. Lock advisory/por proceso no es autoridad contra writers que lo ignoran ni ofrece reentrancia JVM.
- SQLite WAL: https://www.sqlite.org/wal.html ; https://www.sqlite.org/isolation.html — **USAR como contrato**, no como promesa de transacción multi-DB; WAL de cinco bases no equivale a un commit atómico del conjunto.
- SQLite atomic commit: https://www.sqlite.org/atomiccommit.html — **REFERENCIA** para durabilidad, crash, fsync/metadata y escenarios de fallo.
- `readOnly=true` sobre constructor mutante, Path preflight sin descriptor, comprobar sólo generationId, `ATOMIC_MOVE` + `exists`, `FileLock` prestado, `closedDevHost()` falsificable, bool `canOpenAsActive=true` — **DESCARTAR como garantías**.
- Reescribir todo C4J1 + coordinador + puntero + cinco DB en un solo commit — **DESCARTAR** por riesgo de regresión y permiso global. Opción **ELEGIDA**: contrato único previo y B6/B7 por deltas acotados con B5 diferencial, sin reinventar arquitectura.

## B4 — árbol de dependencias, definición de terminado y permisos

Una sola secuencia necesaria. **La columna Estado no implica permiso.**

| Orden | Unidad / problema | Estado verificado | B6 nuevo autorizado sólo si... |
| --- | --- | --- | --- |
| 0 | D2A, D2B0A, D2B0B1, D2B0B2A, D2B0B2B1 | B7 **PASS histórico acotado** | No repetir; conservar XML e invariantes |
| 1 | **D2B0B2B2** — lector DEV real de replay-fences sobre árbol existente | **B1–B5 específicos pendientes**; plan integral aquí | Diseño fail-closed y ruta sin `createDirectories` / `CREATE` desde la primera instrucción, tests original/tampered/missing/symlink/root-swap; compatible con antiguo formato de records; ruta exacta, guard y permiso individual |
| 2 | **D2B0B3** — observación PRE/POST tipada de todos los records bajo owner Maintenance | **DISEÑO, NO-GO**; nombre de agrupación, no código | Auditoría de TODOS los constructores, scope efímero operationId/origin FULL/target/ticket/INTENT, cero raw lease/callback con facultades de mutación, gate/root y evidencias idempotentes |
| 3 | **D2B1** — migrar C4J1 al mismo owner | **B1–B5 históricos NO-GO** | D2B0 lector y puerto PRE/POST aprobados; dueño Maintenance = único dueño canal/lease; eliminar lock propio, conservar VALIDATED-only y test PRE/POST actual afectados |
| 4 | **D2B2** — raíz/descriptor, revocación, seguridad y crash | **PENDIENTE**, no suponer cert | Identidad real raíz/lock a descriptor, no symlink/hardlink, cambios de path, lock poisoning, no callback cooperativo como autoridad; crash/recovery y ensayos concurrentes reproducibles |
| 5 | **S1B1D + S1B2** — CAS puntero exacto y 5 escritores legacy | **B1–B5 históricos NO-GO**, inventario completado | full pointer sequence+ID, operación/fase/owner, no-replace verificado, readback+durabilidad, resultados PRE/POST/UNKNOWN; migración/cerco real de 2 bootstrap y 3 switch/rollback/recover |
| 6 | **S1C/S1D** — admisión física y start/recover/rollback SQL16 | **NO-GO** | WAL-aware sobre target real, 5 DB, sin confundir scratch SEALED con activo, fases journal crash-aware, no rollback tras writes accepted, sin dobles receipts |
| 7 | **S1E + W05-A3A2/B0/B1/C0/C1/D** | **NO-GO integración global** | CI original y API35/APK DEV, UX accesible Cocina; G15 físico sólo campaña humana separada; sin activar productiva ni stock/pagos |

**Regla NO OSCURIDAD:** antes de abrir cada unidad registrar en **esta matriz** rutas exactas, firma de API, clase dueña, operación/sequence/fase, fuente del ticket, efectos de fs, pruebas adversariales, dependencias cerradas y criterio STOP. Las auditorías específicas existentes se reutilizan por referencia. En cada unidad posterior sólo B1/B5 diferencial contra HEAD; B2/B3/B4 comunes se reabren únicamente si cambia alguna hipótesis comprobable. El protocolo exige de todos modos evidencia B1–B5 válida de unidad y SHA + guard antes de su permiso exacto (nunca READY global).

**Propuesta del primer delta** D2B0B2B2: investigar en código actual si el mismo codec `MaintenanceRecordEnvelope` y registro `DurableRecordDirectory.readLatest` pueden leerse mediante lector sin `createDirectories` ni duplicación corruptora. Exigir falso si provider no soporta `SecureDirectoryStream` donde es requisito; devolver testigo de observación, no boolean de admisión al CAS. Pruebas: lectura real de fence legítimo, ausente sin mkdir, symlink bootstrap/replay-fences/fence, alias y reemplazo root, blobs corruptos, sequence/kind/target ajenos, snapshots PRE/POST. Sólo fijar rutas y READY después de B5 propio; podría requerir un primer adaptador `openExisting` y test exclusivo.

## B5 — matriz adversarial, decisiones y NO-GO actual

| Invariante | Prueba requerida | Estado |
| --- | --- | --- |
| Lectura no mutante | faltan directorios, links, bytes extraños, no CREATE/lock nuevo | **NO-GO** lector productivo; Linux synthetic 4/4 no sustituye código real |
| Único writer | otro proceso/owner/lease viejo, lock perdido, colisión en JVM, spoof callback | **NO-GO** C4J1 con owner Maintenance |
| CAS full | ABA N→N+2, stale expected, no-replace, fsync, UNKNOWN, reintento | **NO-GO**, 5 legacy ID-only |
| Journal seguro | crashes antes/después pointer, acceptedWrites, recovery, rollback, receipts | **NO-GO** orquestación SQL16 |
| SQLite físico | WAL/-shm canónicos, 5 DB, target realmente seleccionado, sin scratch como prueba única | **NO-GO** ACTIVE16 |
| Android | API35/APK y campaña G15 cuando exista cierre DEV | **NOT_RUN** integral |

**Disposición:** **B1–B5 INTEGRALES COMPLETADOS COMO UNIFICACIÓN DOCUMENTAL**, no como PASS de funciones futuras. **B5 GLOBAL NO-GO funcional**, `B6/B7 NOT_RUN` en este documento. El progreso correcto es arquitectura preparada y problemas enumerados, no SQL16 resuelto. Cada cambio funcional futuro requiere permiso propio, writer CAS, CI XML original, B7 y guardia. Si un test descubre contradicción, corregir SOLO la hipótesis, no reiniciar todo D2.

**Restricciones inalteradas:** `main`, V4.4, V2 productiva, SQL16 ACTIVE, Apply, pagos, stock real, Auto/Noche, G15 físico OFF; NO APIs pagas, NO ISO/IRAM, NO contaminación de otras ramas.

## Trazabilidad de documentos fuente (sin duplicar)

- `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1_SQL16_ACTIVATION_RECOVERY_MASTER_B1_B5_20261129.md`
- `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1A_ACTIVE_POINTER_WRITER_INVENTORY_B1_B5_20261130.md`
- `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D_AUTHENTIC_ROOT_OWNER_API_B1_B5_20261130.md`
- `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D2B_C4J1_OWNER_MIGRATION_B1_B5_20261130.md`
- `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D2B0B_TYPED_PREPOST_READONLY_FENCES_B1_B5_20261130.md`
- `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D2B0B2_FULL_READONLY_FENCE_AUDIT_B1_B5_20261130.md`
- `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D2B0B2B_SAFE_READ_PREFLIGHT_B1_B5_20261130.md`
- `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D2B0B2B1_B7_PASS_LINUX_SDS_XML4_20261130.md`
- `docs/v5/FARO_S4_W05_A3_KITCHEN_INTEGRAL_ROADMAP_20261128.md`

**Próxima acción operativa única:** revisar rutas/codec/puertos de D2B0B2B2, convertir el diseño integral en B1–B5 diferencial de esa unidad, obtener guardia documental y READY exactamente delimitado si B5 permite; ejecutar B6/B7 dirigidos. No repetir las cinco suites históricas D2 ni intentar D2B1 antes de tener una frontera no mutante.
