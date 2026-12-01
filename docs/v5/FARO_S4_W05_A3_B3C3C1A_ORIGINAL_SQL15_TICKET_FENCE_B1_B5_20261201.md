# FARO V5 — B3C3C1A · original SQL15 historical ticket and replay-fence B1–B5
Fecha 2026-12-01. Unit `S4_W05_A3A1C4J2S1B1D2B0B3C3C1A_HISTORICAL_SQL15_TICKET_FENCE_READONLY_DEV`. Base HEAD `2894cfbd78ab009e7e48471a9f33a041837ba3c7`. Rama `work/s3-night-20261102`.
**B5 CONDICIONAL GO únicamente para lector DEV inerte de ticket SQL15 original+replay-fence previo; NO READY hasta guard documental y permiso exact4. B3C3C1 GLOBAL B5 NO-GO.**

## B1 — lectura real, evidencia y brecha distinta
B3C3C0 B7 PASS en código `a45ffc98e63152367782ea0517e7bec2c4e604ad`, CI `46573752519` SUCCESS y XML original 65/65, guard `46573752546` SUCCESS. Certificó solo journal anterior COMPLETED+accepted y hashes de cinco DB source/target, no el **ticket original SQL15** ni su **fence RESTORE previo**. El S0A (CI `46265674673`, XML3/3) demostró aperturas SQLite 5 DB SQL16 y creación de sidecars WAL/SHM: NO REPETIR.
Código original fuente `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household15Evidence2DevJournaledCutover.kt` verifica ticket SQL15 en `bootstrap/sql15-evidence2-cutover.ticket`: `FARO_SQL15_EVIDENCE2_PREPARED_V1`, checksum SHA-256(payload), campos operation, full origin pointer, target, source, archiveHash, originHash, targetHash, priorTicketHash, priorOperation. La clase histórica compara RESTORE COMPLETED accepted/fence del SQL15, SQL14 ticket previo y su fence. **NO REUTILIZAR su FileStorageGenerationLayout ni FileBootstrapJournal/FileGenerationReplayFence constructors durante el nuevo lector**, pues pueden crear directorios.
El reader `FileSql16DevExistingRecordSnapshotReader.kt` (blob original `0c5b055b3bfebed21ebcb75d7f95b5c65051b316`) ya lee J1 e INTENT con SDS+NOFOLLOW y bytes acotados sin CREATE. El owner `FileSql16DevRootLeaseOwner.kt` (blob `1e0cc71a2b2a5c81b4c0af6f5b79f96034dedba0`) revalida root/fileKey/lease, J1, journal y fingerprint SQL15. `FileGenerationReplayFenceDevExistingTreeReader.kt` ya lee fence original tipado sobre árbol preexistente con SDS. **Ninguno prueba ticket SQL15 original correlacionado con J1 bajo owner nuevo.**

## B2 — comparación V4.4 y reutilización
V4.4 aporta sólo UX Cocina; no ofrece ticket/fence de esta cadena. Reusar sin modificar el codec original de J1+INTENT `Sql16OriginalTicketIntentCodec`, reader SDS, `FileGenerationReplayFenceDevExistingTreeReader.readOriginalRecordDevOnly`, `BootstrapJournalCodec`, owner y gate. No duplicar tests B3C3C0 ni S0A. Mantener SQL15 historial y APIs de selección intactas. No invertir dependencia `:maintenance -> :store:generation`.

## B3 — alternativas
A) Llamar `attestCompletedPredecessorForSuccessor` de generación en runtime: DESCARTAR por dependencia inversa y constructores mutantes.
B) Leer ticket con `Files.readAllBytes` por pathname y devolver "autorizado": DESCARTAR por TOCTOU, falta de identidad y grants.
C) Segmentar byte stream de `SecureDirectoryStream` existente con NOFOLLOW y límite de 4KiB, usar el esquema de digest original **sin escribir**; comparar priorOperation, full selected SQL15, priorTicketHash SHA del J1 e historial/restored fence observado bajo mismo owner: ELEGIR.
D) Deducir que HASH source/target implica ticket/fence válido: DESCARTAR, fue la brecha B3C3C0.

## B4 — scope exact4 y criterios
Cuatro rutas EXCLUSIVAS si guard y READY aprobados:
1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevExistingRecordSnapshotReader.kt`
2. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt`
3. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt`
4. `.github/workflows/faro-v5-s4-w05-a3-b3c3c1a-original-sql15-ticket-fence.yml`
1) Reader: ampliar sólo su lectura descriptor-relative del ticket literal SQL15, parsear formato original acotado, checksum y UTF, exponer DTO **inerte**. No devolver raw channel/FileLock/SQL/Apply.
2) Owner: método `observeOriginalSql15PredecessorTicketFenceDevOnly`: exigir B3C3C0 source/target y fase VAL, selected FULL; ticket SQL15 `priorOperation` y SHA igual al `priorTicketHash` sellado en J1/INTENT, source del ticket=origin SQL14, selected(target SQL15) exacto; journal RESTORE COMPLETED accepted mismo op; fence previo RESTORE presente, sin MIGRATION contradictorio; releer J1/ticket/journal/fence/owner tras observación. Nunca publicar nueva fase/receipt.
3) TEST: sobre fixture sintético existente de `Sql16DevOwnerOperationPhaseBindingT2Test`, añadir exactamente 7 adversariales con ticket SQL15 serializado según fuente original y fence creado **durante el setup del test**, no en método observado: positivo sin cambios de árbol; ticket ausente; bytes corruptos; mismatch J1/INTENT con previous ticket SHA falso; replay-fence faltante; fence MIGRATION conflicting; ticket seleccionado SQL15 mismatch con SHA J1/INTENT coherente. Total esperado XML 72=65 previos + 7 nuevos.
4) Workflow nuevo y dirigido Linux Temurin JDK21, preflight HEAD^ exact4, XML original con 72 casos, artifact siempre, guard obligatorio.
NO se permite crear archivos al observar, modificar código de S0A o de C4J1, tocar otros tests, mover pointer ni ejecutar SQLite. SQL15 DB del test de B3C3C0 son bytes sintéticos, **NO acredita integridad SQLite histórica**, SQL14 ticket+fence sigue pendiente.

## B5 — auditoría adversarial
GO condicional **sólo** si owner es único y no exporta grant, lectura SDS/NOFOLLOW desde raíz existente, nlink/fileKey del ticket y fence, límites de bytes, igualdad SHA con J1 auténtico, plena secuencia pointer/operation y relecturas posteriores; fallar cerrado al missing, tampered, SHA coherente pero ticket mal ligado, MIGRATION, wrong phase, revocación de host o cambio de root. Uso test-only de preparadores mutantes es admisible, nunca trasladarlos al lector.
**NO-GO B3C3C1 global, SQL16 source+target física con WAL, ticket/fence SQL14 completo, C4J1/D2B1, PRE/POST, SQL16 ACTIVE, CAS, Apply, V2 productiva, pagos, stock y Auto/Noche.** No B6 de esta subunidad sin guard documental SUCCESS, permiso READY exact4 y preflight. No prometer PASS hasta XML y B7.
