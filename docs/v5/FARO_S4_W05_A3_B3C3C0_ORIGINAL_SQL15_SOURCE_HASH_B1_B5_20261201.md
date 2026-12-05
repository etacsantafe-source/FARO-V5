# FARO V5 — B3C3C0: fuente SQL15 original, hash cinco DB + journal anterior (B1–B5)

Argentina 2026-12-01. Baseline `39a5dcfa656415bc1e8c7cfc957687ab8be0bb37`, rama `work/s3-night-20261102`, unidad `S4_W05_A3A1C4J2S1B1D2B0B3C3C0_ORIGINAL_SOURCE_SHA256_READONLY_DEV`.

**B5 GO CONDICIONAL sólo para observación cripto inerte SQL15 source DEV Linux/JDK21. B5 NO-GO global para WAL físico real, PRE/POST, C4J1, CAS, SQL16 ACTIVE y producción.** No READY heredado ni B6 hasta guard documental y permiso exact4.

## B1 — evidencia viva del bloque y frontera

B3C3A B7 PASS original 49/49 (guard `46571821356`); B3C3B B7 PASS original 57/57 (código `cb85136bf0e5cf3335c4f372b821166ace8a15fd`, guard `46572731237`, CI `46572731085`, ZIP `15450828736`, SHA256 `bc9139431219fb00a29c9363639bda39b47b6f1d6d412870ad096edb978f4b8a`), cierre `39a5dcfa656415bc1e8c7cfc957687ab8be0bb37` guard `46573071715` SUCCESS, writer RELEASED 2567, permiso BLOCKED. No reejecutar B7 por inercia.

`FileSql16DevExistingRecordSnapshotReader` ahora devuelve targetHash original autenticado con J1/INTENT, pero el DTO aún no expone el `sourceHash` ni `priorOperation` que ya están sellados dentro del mismo ticket. `FileSql16DevRootLeaseOwner` B3C3B verifica target SHA bajo único owner, sin CREATE ni FileLock exportado; el origen SQL15 puede existir en `generations/generation-SHA(origin.generationId)` sin ser examinado por B3C3B. `FileSql16WalIntentLedger.fingerprint(source,true)` compara original J1 sourceHash con SHA256 de cinco SHA256 en orden WORKSPACE_V2; el constructor legacy abre `DurableRecordDirectory` y no se puede usar para observación no-creadora. `FileSql16DevExistingRecordSnapshotReader.readAllLatestJournalsDevOnly` contempla journal terminal COMPLETED sin crear. Para el antecedente SQL15 real, `FaroV5Household15Evidence2DevJournaledCutover.attestCompletedPredecessorForSuccessor` exige RESTORE COMPLETED+accepted, ticket anterior y fence previo; **este C0 observará solo el journal previo y hashes, no su ticket/fence anterior completo**; no equivale a ese witness histórico.

## B2 — reuse y V4.4

Conservar B3C3B (57/57), mismo `FileSql16DevRootLeaseOwner`, reader J1/INTENT SDS, journal scan existente, `GenerationStoreFiles.WORKSPACE_V2`, NoFollowLinks, `SHA256(SHA256(db1)||...||SHA256(db5))`; V4.4 no implementa ni certifica estas pruebas. No cambiar codecs, stores, SQL, V4.4, main, C4J1 ni métodos de mutación.

## B3 — alternativas

A: crear Ledger/Format/Layout para reutilizar fingerprint: DESCARTAR por mkdir y lease legacy. B: afirmar PRE a partir del hash del origen: DESCARTAR por falta SQLite WAL physical, ticket SQL15 anterior completo y closed-host real. C: duplicar root FileLock o aceptar `borrowed channel`: DESCARTAR por collage de autoridad. D: **ELEGIR** nuevo método `observeOriginalSourceFingerprintDevOnly` owner-bound, exigir target B3C3B verdadero en la misma observación, J1 sourceHash/priorOperation del INTENT original, journal previo RESTORE COMPLETED accepted y source FULL; leer cinco DB bajo SDS anclado, metadata/sidecar checked, digest limitado (64 MiB/DB) y comparar, revalidar owner/phase/INTENT/prior journal. Retorno DTO inerte.

## B4 — rutas y pruebas dirigidas

Tras guard documental SUCCESS, emitir READY **exact4** para:
1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevExistingRecordSnapshotReader.kt`: añadir `sourceHash` y `priorOperation` al DTO interno que deriva del J1/INTENT sin cambiar el codec.
2. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt`: observación limitada con el MISMO owner y gate; validar J1, COMPLETED+accepted anterior, source format/sidecars shape y SHA con SDS y NOFOLLOW, nunca mkdir/SQLite/CAS.
3. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt`: **8 tests B3C3C0** nuevos en fixture aparte: happy source+prior/árbol no modificado; corrupción bytes igual tamaño; sourceHash falso aunque J1/INTENT coherentes; previo ausente; previo COMPLETED no accepted; DB source ausente; source WAL material; host revocado. Sin editar 57 asserts previos B3B2/C0/C1/C3A/C3B.
4. `.github/workflows/faro-v5-s4-w05-a3-b3c3c0-original-source-sha256.yml`: Linux/JDK21 preflight exact4 y `:maintenance:test` clase original con XML esperado **65/65 = 8 nuevos + 57 afectados**, 0 failures/errors/skipped; artifact original siempre en fallo.

## B5 — disposición y adversarial

**GO condicional exclusivamente source hash y journal previo observados bajo owner** si el diseño no exporta bytes/lease como credencial, no abre otro FileLock, no crea directorios, rechaza operación ajena, source=target, root alias/hardlink/symlink, DB faltante o >64 MiB, SHA incorrecto, antecesor sin COMPLETED+materialWritesAccepted, actual no VAL o fence original presente, material WAL, sidecar journal, callback host revocado y cambios entre lecturas. Validar árbol intacto.
**NO-GO para PRE/POST real**: no se verifican ticket y fence históricos SQL15 reales, respuesta SQLite/WAL semántica, atomicidad adversarial, C4J1 migrado ni durabilidad de CAS. B3C3C1 deberá cerrar esos huecos. D2B1 preauditado pero NO-GO hasta entonces. V2 productiva, SQL16 ACTIVE, pagos, Apply, stock real, Auto/Noche OFF. No READY hasta guard exacto.
