# FARO V5 — B3C3C1B · original historical SQL14 ticket/fence — B1–B5

Fecha: 2026-12-01. Rama: work/s3-night-20261102. Base verificada: 19a5a50fc89ac4fe2e638452a9e47ca2ff4ea1f1.
Unidad propuesta: S4_W05_A3A1C4J2S1B1D2B0B3C3C1B_HISTORICAL_SQL14_TICKET_FENCE_READONLY_DEV.
Estado: **DOCUMENTAL; B5 GO CONDICIONAL SOLAMENTE, SIN READY Y SIN B6/B7**. C4J1/D2B1 NO-GO.

## B1 — Evidencia y brecha real
- B3C3C1A B7 PASS original XML72/72, code 958060324a166d1be84d3009ffce5fa9a808f028, CI 46678591593, guard 46678591179, cierre/guard 46679387924. No repetir.
- El lector Maintenance FileSql16DevExistingRecordSnapshotReader lee el ticket SQL15 original con versión FARO_SQL15_EVIDENCE2_CUTOVER_V1, checksum SHA256 de payload y SHA256 de bytes completos; el owner FileSql16DevRootLeaseOwner enlaza J1/INTENT SQL16, journal RESTORE COMPLETED SQL15 y fence RESTORE SQL15 (B3C3C1A), no el SQL14 original.
- Fuente primaria del repo: FaroV5Household14Evidence2DevJournaledCutover.kt (blob 9de55b68e62cbf97d5acd21198f208e6addbfd34), ruta literal bootstrap/sql14-evidence2-cutover.ticket, versión FARO_SQL14_EVIDENCE2_CUTOVER_V1. Formato byte: DataOutputStream.writeUTF(version, operation), writeLong(origin.sequence), writeUTF(origin.generationId, target, source, archiveHash, originHash, targetHash); payload concatenado con 32 bytes SHA256(payload). No incluye priorOperation ni priorTicketHash. Tamaño 65..4096, SHA256(ticket completo) es la referencia del SQL15.
- Fuente primaria SQL15: FaroV5Household15Evidence2DevJournaledCutover.kt (blob 4a96313f7c4e49514d2e68bc025abc41e77d42e0) exige prior SQL14 operation y SHA256 del ticket literal; RESTORE COMPLETED/accepted y fence RESTORE SQL14, ausencia de MIGRATION contradictoria. En B3C3C1A su fixture anterior usa SHA SQL14 sintético de 64 'd', no un ticket SQL14 real.
- Criterio de salida acotado: observación DEV inerte del ticket SQL14 real y su journal/fence bajo EL MISMO Maintenance owner, sin nueva fase, sin SQLite ni CREATE. El selected actual sigue SQL15; no exigir selected actual SQL14.

## B2 — V4.4, reutilización y dependencia
V4.4 ofrece referencia UX Cocina, NO un protocolo durable original SQL14→SQL15→SQL16. Reutilizar reader con SecureDirectoryStream+NOFOLLOW y límites; owner único y método B3C3C1A; BootstrapJournalCodec y FileGenerationReplayFenceDevExistingTreeReader. No introducir dependencias Maintenance→store:generation, no invocar constructores históricos que pueden mutar root, ni rehacer B3C3C1A 72 tests o S0A SQLite3.

## B3 — Investigación de alternativas y decisión
Referencias externas primarias verificadas el 2026-12-01:
- Oracle JDK21 SecureDirectoryStream: https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/SecureDirectoryStream.html (ADAPTAR; open descriptor-relative con NOFOLLOW; no garantiza transacción atómica entre streams contra proceso hostil).
- Android SecureDirectoryStream: https://developer.android.com/reference/java/nio/file/SecureDirectoryStream (REFERENCIA de API, no prueba Android física).
- SQLite WAL oficial: https://www.sqlite.org/wal.html (REFERENCIA; ni ticket ni SHA prueban consistencia SQLite; sidecars necesitan valoración aparte).
Alternativa A: ejecutar/readTicket original de generation o constructor FileBootstrapJournal: DESCARTAR por dependencia inversa, side effects y dueño ajeno.
B: Files.readAllBytes(path) + hash: DESCARTAR por TOCTOU/alias, ni journal ni fence.
C: ampliar whitelist exacta SQL14 de lector descriptor-relative SDS, parser de bytes original acotado y doble lectura owner; verificar encadenamiento por priorOperation/priorTicketHash del SQL15: ELEGIR, DEV inerte.
D: inferir SQL14 por journal RESTORE SQL15 o cinco DB SHA: DESCARTAR; no liga ticket SQL14 ni fence.

## B4 — Contrato diferencial y pruebas
Rutas EXACTAS propuestas para futuro READY, únicamente tras guard documental y permiso independiente:
1. v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevExistingRecordSnapshotReader.kt
2. v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt
3. v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
4. .github/workflows/faro-v5-s4-w05-a3-b3c3c1b-original-sql14-ticket-fence.yml

Reader: admitir SÓLO bootstrap/sql14-evidence2-cutover.ticket en whitelist literal, con SDS/NOFOLLOW, fileKey+nlink, bytes≤4096 y checksum original. DTO SQL14 tipado operation/origin/target/source y SHA del ticket completo; hash no crea credencial.
Owner: nuevo método DEV exclusivamente observacional; reusar attest B3C3C1A; exigir ticket14.operation=SQL15.priorOperation, SHA(ticket14)=SQL15.priorTicketHash, selectedSQL14=SQL15.origin full (sequence+1, generation), origin/source SQL14 vinculados, journal RESTORE COMPLETED/accepted SQL14 con previous=SQL14.origin y target=SQL14.target, fence RESTORE SQL14 sin MIGRATION. Releer SQL14 ticket/SQL15 ticket, journals/fence/owner antes de retorno; ninguna fase, cursor, lease o grant sale por API.
TEST: caracterización original con serializador byte-for-byte SQL14 ejecutado SOLO en fixture; positivos sin mutación de árbol; negativos missing/corrupt checksum, SQL15 priorTicketHash coherentemente falso, priorOperation ajena, selectedSQL14 incoherente con origen SQL15, journal ausente/incompleto/sin aceptación, fence RESTORE ausente o MIGRATION contradictorio, alias/symlink/host revocado. No inventar total XML; workflow JDK21 scoped recoge XML original para auditoría.
Workflow: JDK21 Ubuntu, preflight EXACT4 contra HEAD^ READY, suite dedicada y XML original como artefacto; revisar rutas existentes y no tocar CI histórica.

## B5 — Auditoría previa adversarial / decisión
**GO CONDICIONAL A GUARD DOCUMENTAL Y READY EXACT4** para implementar SÓLO el lector inert SQL14 y pruebas. Fallar cerrado ante checksum, versiones, longitudes, UTF, nlink, symlink, archivo removido/reemplazado, secuencia incorrecta, operación/fence/journal extraño, alteración host/root/lease durante lectura. No exigir puntero seleccionado SQL14 (ya fue sustituido por SQL15). Comparación antes/después no certifica atomicidad frente a escritor no cooperativo. Ningún ticket/fence debe convertirse en PRE/POST, Apply, CAS, SQL16 ACTIVE.
**NO-GO global:** B3C3C1C WAL físico, D2B1/C4J1, Android, V2 productiva, pagos, stock real, Auto/Noche. NO publicar READY antes de guard SUCCESS y verificación de blobs y rutas; no declarar B7 sin CI/XML original.
