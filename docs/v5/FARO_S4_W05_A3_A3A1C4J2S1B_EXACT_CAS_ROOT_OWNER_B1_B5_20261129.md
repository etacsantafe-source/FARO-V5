# FARO V5 — W05-A3A1C4J2 S1B · full-pointer CAS, dueño de root y límites verificables

Fecha local: 2026-11-29. Rama \`work/s3-night-20261102\`. Baseline \`1c2e2a22a2db63011337d08bf7d9c29bdc4c5e6e\`.
Unidad estratégica \`S4_W05_A3A1C4J2S1B_SQL16_EXACT_POINTER_CAS_DEV\`.
**B1–B5 auditados, B5 NO-GO para publicar un CAS real o conectar S1B en el host. B6/B7 de S1B NOT_RUN, NO READY.** Hacer primero S1B0, una caracterización aislada exact2 con permiso independiente.

## B1 — fuentes reales y riesgo

- S1A B7 PASS DEV: código \`a8ff520fbebe3d716401e83600ebad20030c4915\`, CI \`46331469346\` SUCCESS XML originales 56/56, cierre \`1c2e2a22a2db63011337d08bf7d9c29bdc4c5e6e\` y guardia final \`46331755427\` SUCCESS; permiso consumido BLOCKED, writer RELEASED epoch2420. S0B1C2C POST B7 PASS 58/58; S0B1C2B PRE B7 PASS 26/26. NO repetir.
- \`v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileActiveGenerationPointer.kt\` blob \`9b101a489819297ddf70406b990e5e5952de2a7b\`: \`ActiveGenerationPointer\` tiene ID+sequence, pero el puerto \`compareAndSet(expectedGenerationId,targetGenerationId)\` sólo compara ID y después llama a \`DurableRecordDirectory.publish\`. Tras un ciclo source N → target N+1 → source N+2, una solicitud antigua \`compareAndSet(sourceId,targetId)\` no detecta ABA, publica N+3.
- \`v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/DurableRecordFiles.kt\` blob \`608097f740bcbabf927db13bc18983e74df81c37\`: \`publish\` comprueba \`Files.exists(finalPath)\` y luego \`Files.move(temporary,finalPath,ATOMIC_MOVE)\`. No implementa por sí mismo un CAS interproceso; bajo ciertos sistemas ATOMIC_MOVE de destino existente es implementation-specific. **No afirmar protección contra escritores que ignoren el root lease.**
- \`GenerationSwitchCoordinator.kt\` blob \`d6819bf17b5d45a365908257a31b7e2fdd39006f\`: switch, recover y rollback comparan generationId en varias ramas y pueden perder sequence. \`ValidatedGenerationActivation.kt\` blob \`b5d7e2f25875e4416ca09f26ed39dce4c999f01f\` invoca admisión booleana no ligada a operationId. No intervenir esos contratos como parte de S1B0.
- Root owner C4J1 \`FaroV5Household16Evidence2DevJournaledCutover.kt\` blob \`54a708b51616d2744ae121b65c0e563da8b7e74d\` abre \`finance9-dev-root.lock\` con \`FileChannel.tryLock()\`, validando closedDevHost y gate. El ledger PRE comparte el lock y sólo puede prestarlo; \`OverlappingFileLockException\` no significa que otro canal pueda usarlo o actuar de dueño. \`FileSql16WalIntentLedger.kt\` blob \`8133a14a31cd7ab8e6291425ae688fdd8dd81862\` prueba la colisión real en JVM.
- El CAS de S1B no puede dar capacidad a \`GenerationPreSwitchAdmissionPort\` ni a SQL16 ACTIVE a partir de S1A/POST. Hace falta operación concreta, ticket auténtico, lease raíz único, foreground y full pointer inmediato, más garantizar colaboración de TODOS los escritores.

## B2 — reutilización y V4.4

Reusar tipado \`ActiveGenerationPointer\`, J1 ticket, operación RESTORE, materialWriteGate, root lock C4J1, journal \`SWITCH_PREPARED\`, política S1A, S0 PRE/POST físicos y pruebas idempotentes; preservar los cinco SQLite originales Kitchen. V4.4 sirve sólo para UX; no copiar protocolo de almacenamiento. S1A, S0, W1/W2/W3, A1/A2E y S2 ya certificados no se reabren. Evidence≠Reality, único writer y no APIs pagas.

## B3 — opciones contrastadas y documentación

Fuentes primarias verificadas:
- Java 21 FileLock: https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/FileLock.html — algunos locks son advisory y dependen de escritores cooperativos; lock JVM-wide no reentrante.
- Java Files.move: https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/Files.html — con ATOMIC_MOVE y destino existente el resultado es implementation-specific; check-then-move no es CAS.
- SQLite: https://www.sqlite.org/wal.html y https://www.sqlite.org/isolation.html — un snapshot por conexión WAL no da commit atómico conjunto de cinco DB.

Opciones:
A. Añadir \`if(pointer.read()==originFull)\` antes del CAS legacy ID-only y llamarlo sin lock: **RECHAZAR**. TOCTOU y ABA si otro escritor cambia después del if.
B. Usar FileLock correcto sólo en la llamada nueva, dejando escritores anteriores sin obligación de obtenerlo: **NO-GO para afirmaciones de exclusión global**; debe auditarse/centralizarse todo autor de puntero y ser fail-closed.
C. Reemplazar genéricamente el puerto \`compareAndSet\` y \`GenerationSwitchCoordinator\` en un mismo commit: **RECHAZAR** por superficie amplia, compatibilidad histórica y ausencia de pruebas negativas originales.
D. **PREFERIR** caracterizar físicamente las brechas en S1B0 (sólo TEST \`@TempDir\`, sin código productivo) y luego introducir una API DEV-only de expected FULL pointer bajo el mismo root lease auténtico, operationId/ticket y secuencia, sin conectar al host hasta S1C/S1D. Cada nueva subunidad con B1–B5/guard/READY exactos.
E. Para publicación exacta, evaluar \`DurableRecordDirectory\` por file creation no-replace y fsync/consistencia, sin asumir ATOMIC_MOVE equivale a CAS bajo concurrent writers no cooperativos. **Investigación técnica pendiente**.

## B4 — ruta segura y árbol

- **S1B0 (siguiente, aislada):** test de caracterización de ID-only ABA y bypass de root lock LEGADO, con @TempDir y XML original; dos rutas exactas declaradas en \`FARO_S4_W05_A3_A3A1C4J2S1B0_LEGACY_CAS_CHARACTERIZATION_B1_B5_20261129.md\`. B7 PASS de esa unidad sólo prueba la brecha; NO habilita CAS ni S1B global.
- **S1B1:** diseño y test de única publicación exacta por full \`ActiveGenerationPointer\`, bajo lock raíz C4J1 auténtico, verifica readback+sequence y revoca ante ABA, owner inválido, operación/ticket foráneos, journal incorrecto, gate/foreground falso, \`Long.MAX_VALUE\`, archivo destino duplicado. Rutas funcionales NO congeladas todavía.
- **S1B2:** auditar e incorporar los escritor(es) legados de puntero al protocolo cooperativo; si no puede garantizarse, mantener producción y activación SQL16 bloqueadas. No reemplazar camino legacy sin retrocompatibilidad B7.
- S1C admisión PRE/POST por operación y S1D activación/recover/rollback siguen separadas. S1E aceptación global posterior.

## B5 — revisión adversarial y decisión

Probar (1) source→target→source ABA con secuencia cambiada, (2) modificación ID-only mientras otro actor realmente retiene root lock, (3) lock no reentrante en JVM, (4) exact full-pointer observado vs stale ID, (5) actualizaciones repetidas y secuencia monotónica, (6) falla de id incorrecto, (7) no alteração de journal/SQL15 de aplicación (la mutación de puntero es sólo de \`@TempDir\`). No disfrazar un test de reproducción de vulnerabilidad como aceptación de seguridad.
**S1B REAL B5 NO-GO** hasta resolver prueba de exclusión global bajo owner verdadero, operación/ticket y atomicidad de publish. **S1B0 B5 GO sólo de pruebas de caracterización** bajo su guard/READY independiente. S1B B6/B7 NOT_RUN. Productive V2/SQL16 ACTIVE, stock real, pagos, Auto/Noche y G15 OFF.
