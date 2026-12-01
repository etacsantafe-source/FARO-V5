# FARO V5 — W05-A3 / S1B1D2B0B3B1B1 · ticket J1 + INTENT originales, B1–B5 diferencial

Fecha: 2026-11-30. Repo `etacsantafe-source/FARO-V5`, rama `work/s3-night-20261102`.
HEAD auditado `6016a472c517a703deb8d94fa573cc9044ed3d89`. Unidad futura: `S4_W05_A3A1C4J2S1B1D2B0B3B1B1_J1_TICKET_INTENT_READONLY_DEV`.
**B5: GO CONDICIONAL limitado a un lector de observación DEV/Linux/JDK21. NO READY en este checkpoint, NO B6/B7, NO-GO para B3B1B global, PRE/POST, C4J1, SQL16 ACTIVE, CAS, Android y producción.**
Se reutiliza la auditoría maestra `FARO_S4_W05_A3_S1B1D2_INTEGRAL_UNIFIED_B1_B5_EXECUTION_CONTRACT_20261130.md`, los readers B3B0/B3B1A y RAW B3B1B0. No repetir sus auditorías ni sus B7. Ruta CI corregida B3B0 B7 PASS, guard `46519836932` SUCCESS y checkpoint `6016a472...`; writer `RELEASED` epoch 2517 y permiso `BLOCKED` al iniciar.

## B1 — evidencia y brecha comprobada

1. `FileSql16WalIntentLedger.kt` blob `8133a14a31cd7ab8e6291425ae688fdd8dd81862`: `Ticket`, `Intent`, `readTicket`, `encode` y `decode` son privados. `readTicket` verifica tamaño 65..4096 bytes, checksum SHA-256 de payload, versión UTF `FARO_SQL16_EVIDENCE2_PREPARED_V1`, campos tipados y rechazo de bytes extra; devuelve también SHA-256 del **ticket completo**. `Intent` usa `MaintenanceRecordEnvelope` con payload version int 1 y ticketSha256, operación, origen FULL, destino, fuente y hashes. `prefix(operation) = "intent-" + MaintenancePathIdentity.sha256Hex(operation.value)`, sequence original 1. Constructor del ledger crea directorios vía `FileActiveGenerationPointer`, `FileStorageGenerationLayout`, `FileBootstrapJournal` y `DurableRecordDirectory`, y `acquire` puede crear el lock. Ningún método del ledger se admite como read-only estructural.
2. Original C4J1 `FaroV5Household16Evidence2DevJournaledCutover.kt` blob `54a708b51616d2744ae121b65c0e563da8b7e74d`: publica J1 en `bootstrap/sql16-evidence2-cutover.ticket` con `DataOutputStream.writeUTF`, `writeLong`, SHA-256 payload y `ATOMIC_MOVE`. `FileSql16WalIntentLedger.readTicket` ya es consumidor de este formato; **no cambiar ni reemitir** el ticket original.
3. Lector existente `FileSql16DevExistingRecordSnapshotReader.kt` blob `6cea5f5729af3a0949c30402351b42b197228006` usa `SecureDirectoryStream`, `NOFOLLOW_LINKS`, fileKey/nlink, longitudes máximas y cero mkdir/CREATE; `Area.INTENTS` ya lee envelopes secuenciados del directorio preexistente, pero carece de lectura exacta del archivo ticket J1 RAW del padre `bootstrap`. `readWorkspaceV2MarkerDevOnly` es ruta RAW exclusiva para `generation-format`, **no ampliarla a lectura RAW arbitraria**.
4. `FileSql16DevTypedCoreRecordsReader.kt` blob `58b2105153788e2a89f3f32f0ca84404865c86cf` da puntero FULL, journal de una operación y descriptor; no autentica ticket ni INTENT. XML original B3B1B0 40/40, CI `46518576490` SUCCESS y la ruta workflow B3B0 se corrigió después sin tocar Kotlin. Nada de esto es certificación ticket/INTENT.
5. Falta un codec de lectura única compartida para J1+INTENT, apertura SDS exacta del ticket, validación cruzada contra los bytes originales y prueba de invariancia de árbol; sin eso **B3B1B1 NO IMPLEMENTADO**. Tampoco hay aún barrido all-operations del journal (B3B1B2) ni owner-bound PRE/POST (B3B2/B3C).

## B2 — comparación, compatibilidad y reutilización

V4.4 sólo es referencia UX Cocina, no ofrece ticket SQL16/J1 ni root SDS. **Reutilizar** codificación C4J1 y Ledger sin transformar bytes, `MaintenanceRecordEnvelope`, validadores tipados, prefijo SHA de operación y lector SDS único B3B0. Separar `Sql16OriginalTicketIntentCodec` puro de fs/locks con decodificadores compartidos; el ledger delegará su decodificación al mismo código con igualdad de payload y golden bytes antes/después. La observación DEV sólo retorna datos inertes/identidades verificadas, jamás capacidad de ownership ni admisión. No crear otro ledger, canal, writer, root lease, record directory ni procedimiento de publish. No tocar el formato durable del ticket o INTENT, el estado VALIDATED ni el método original `readLatest`. Regresiones B3B0/B3B1A/B3B1B0 y suite ledger **sólo** por cambios a sus dependencias, sin reabrir B7 históricos no impactados.

## B3 — alternativas técnicas (reutilizar investigación maestra)

Referencias primarias ya auditadas: Oracle Java 21 `SecureDirectoryStream` (https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/SecureDirectoryStream.html), `FileLock` (https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/FileLock.html), SQLite WAL (https://www.sqlite.org/wal.html). Dos caminos:
- **ADAPTAR** lector B3B0: nueva lectura **exacta privada** de `bootstrap/sql16-evidence2-cutover.ticket` bajo descriptor SDS de root→bootstrap, con `READ`+`NOFOLLOW_LINKS`, límite 4096, nlink==1, fileKey/size antes-después y revalidación raíz. `Area.INTENTS` continúa usando envelope existente, seq==1. Codec puro compartido produce J1 y su sha full; decode INTENT y cotejo bit a bit de campos + sha; sin semántica nueva.
- **DESCARTAR** leer ticket por `Path` tras preflight, instanciar ledger/C4J1/record directory, duplicar parseo en lector DEV, `raw=true` genérico, inferir permiso desde un `ticketSha256` válido, ignorar checksum o tratar hash como firma/autorización. SHA no autentica contra un adversario capaz de sustituir ticket **y** recalcular hashes; sigue faltando owner/root/estado.
- Si la extracción de codecs altera bytes originales o exige interfaces públicas, **STOP** y volver a B2/B5; no forzar refactor.

## B4 — alcance exacto de B6 futuro y aceptación

**Rutas propuestas para nuevo permiso READY sólo tras guard documental SUCCESS y revalidación B5/HEAD**:
1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16OriginalTicketIntentCodec.kt` (NUEVO, codec puro interno de fuente única).
2. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16WalIntentLedger.kt` (delegación mínima de encode/decode ya existentes; no cambiar operaciones ni constructores).
3. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevExistingRecordSnapshotReader.kt` (SDS de ticket literal; no API RAW general).
4. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevJ1TicketIntentReadOnlyT2Test.kt` (pruebas DEV/Linux).
5. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0b3b1b1-ticket-intent-readonly.yml` (CI Linux/JDK21 + XML original, hashes y guard con `FARO-UNIT` exacto; aislar routing para no falsos rojos).

API propuesta interna: `readOriginalJ1TicketAndIntentDevOnly(operation: MaintenanceOperationId): ObservedJ1TicketIntent?`; solo testigo inerte con operación, origen FULL, target y SHA comprobados. Falta ticket o INTENT: `null` significa **NO OBSERVADO**, no elegibilidad; registro presente incoherente, corrupto, alias, secuencia!=1, operación equivocada, root/parent sustituido: fail closed. Prohibir `readTicketRaw(prefix)` o paths controlados por caller.

Pruebas nuevas dirigidas: par original J1+INTENT y árbol sin cambios; faltan ambos (sin mkdir); falta solo uno (no certifica par); versión/tamaño/checksum y trailing alterados; SHA del ticket completo versus INTENT; variación de operación, sequence, origin FULL, target/source/4 hashes/predecesor; envelope/seq INTENT falsos; ticket symlink/hardlink; bootstrap/intents symlink; sustitución raíz antes/durante; provider sin SDS; no CREATE/lock. Conservar golden bytes de escritores originales y regresiones **impactadas** de la lectura compartida y ledger. No inventar cantidad XML hasta CI y auditoría B7 de nombres exactos.

## B5 — ataques, STOP y disposición

- **No authority**: ticket/INTENT sólo observación. Ningún cambio a C4J1, PRE/POST, ledger activation, active pointer, DB/WAL, root lease ni dependencia de Android. `FileLock` advisory no prueba exclusión de escritores no cooperativos, `fileKey`/nlink no prueban ausencia de ABA concurrente.
- **Read-only estructural**: ninguna llamada a `FileSql16WalIntentLedger` constructor, `FileActiveGenerationPointer`, `FileStorageGenerationLayout`, `FileBootstrapJournal` o `DurableRecordDirectory` dentro del lector. Fallo al abrir SDS, root ausente, symlink/hardlink o cambio de identidad: excepción sin fallback Path. La lectura puede afectar metadatos atime; no prometer cero escrituras físicas absolutas.
- **Inmutabilidad**: ticket J1 sin sobrescribir, envelope INTENT original seq1, operación+origen FULL+target+source+hashes+priorTicketHash+priorOperation idénticos, sin normalización de campos ni reinterpretación de formato.
- **STOP**: si no puede preservarse bit a bit el codec, si se requieren rutas fuera de las cinco, si B3B0/B3B1A/B3B1B0 sufren regresión impactada, si hay CI roja, permiso/no-guard, writer ajeno HELD, o si una prueba requiere crear archivos durante observación.

**B5 GO CONDICIONAL para preparar permiso individual de estas cinco rutas, NO-GO para ejecutar B6 en este checkpoint.** Requiere: documento publicado+guard B1–B5 SUCCESS, reviewed_head y blob del documento, READY solo de esta unidad en commit documental posterior, guard READY SUCCESS, writer CAS contra HEAD, preflight exact5, B6 con FARO-UNIT, CI Linux/JDK21 + XML originales, B7 independiente, consumir permiso, checkpoint y liberar writer. B3B1B2 escaneo de TODO el journal requiere otro permiso. B3B1B global sigue NO-GO.

SQL16 ACTIVE, V2 productiva, Apply, pagos, stock real, Auto/Noche y campaña física G15 OFF. Main/V4.4 intactos. Sin APIs pagas ni ISO/IRAM.
