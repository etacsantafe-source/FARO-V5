# FARO V5 · W05-A3 S1B1D2B0B3B1A — B1–B5 diferencial, registros tipados CORE (DEV)
Fecha 2026-11-30. Repo `etacsantafe-source/FARO-V5`; rama `work/s3-night-20261102`; HEAD de auditoría `99a719216bbbffd22d858dbba4672ec5012d2e00`.

Autoridades reutilizadas: `docs/v5/FARO_S4_W05_A3_S1B1D2_INTEGRAL_UNIFIED_B1_B5_EXECUTION_CONTRACT_20261130.md`; `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D2B0B3B_TYPED_ALL_RECORDS_READER_B1_B5_20261130.md`; cierre B3B0 `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D2B0B3B0_B7_PASS_EXISTING_RECORD_SNAPSHOT_XML14_20261130.md`. No rehacer B3B0 ni B3A, SQL16 ACTIVE sigue OFF.

## B1 — evidencia exacta y dependencia no resuelta

- B3B0 lector de envelopes reales `FileSql16DevExistingRecordSnapshotReader.kt` blob `32b03b046d91d3d53fb0be0597d8e87acc8aef98`: `readLatest(area,prefix,generationId?)`, devuelve `DurableRecord(sequence,bytes)` tras SDS+NOFOLLOW y checksum; únicamente áreas ACTIVE, JOURNAL, INTENTS, REPLAY_FENCES, GENERATION; no crea directorios; no es owner ni permiso. B7 14/14, CI `46456014584`, guard cierre `46456645823` SUCCESS, writer RELEASED 2505.
- Codecs `MaintenancePersistenceCodecs.kt` blob `8b3ca27732132ef24889c9720c72dc201ca17a62`: `ActiveGenerationPointerCodec.decode`, `BootstrapJournalCodec.decode`, `StorageGenerationDescriptorCodec.decode` consumen `MaintenanceRecordEnvelope` (magic/version/length/SHA). `ActiveGenerationPointer` tiene full identity sequence+generationId; `PersistedBootstrapJournal` sequence+entry, target/operation/fase/accepted, y descriptor conserva ID/fingerprint/timestamp.
- `FileActiveGenerationPointer.kt` blob `9b101a489819297ddf70406b990e5e5952de2a7b`: durable prefix `active`, secuencia del record debe coincidir con `pointer.sequence`. Constructor `DurableRecordDirectory` llama `createDirectories`: prohibido construirlo en lector B3B1A.
- `FileBootstrapJournal.kt` blob `c61a2f7d5e952006c52ff0649b981e8df7fc3bc4`: prefix `journal-<sha256(operationId.value)>`, record latest con secuencia tipada y `entry.operationId` exacto. Puede contener múltiples operaciones históricas y secuencias. **B3B1A valida una operación provista, NO enumera todas**; inventario global/pending y coherencia inter-operación requieren B3B1B.
- `FileStorageGenerationLayout.kt` blob `a1ebd4ce3c4a0f54284dacae1af0490ba7c73efa`: ruta `generations/generation-<sha256(generationId.value)>/descriptor-00000000000000000001.bin`, descriptor secuencia **1 immutable** y ID exacto; constructor `createDirectories(generations)` prohibido en reader B3B1A.
- `ExistingGenerationFormatReader.kt` usa `generation-format` **raw bytes prefijo + SHA**, NO `MaintenanceRecordEnvelope`. B3B0 valida envelopes; no forzar `generation-format` por B3B0 ni fabricar record. Marker y cinco DB se difieren.
- `FileSql16WalIntentLedger.kt` blob `8133a14a31cd7ab8e6291425ae688fdd8dd81862` mantiene ticket e INTENT privados; constructor mutante, `requireBacking` mutante y bridge raw FileLock a C4J1. No abrir en B3B1A. Ticket/INTENT/read-only y enumeración multi-journal quedan B3B1B/B3B1C.
- `AGENTS.md`, protocolo de siete bloques, puntero, permiso BLOCKED y writer RELEASED fueron recuperados desde HEAD; `main`/V4.4 congelados.

## B2 — comparación y reutilización sin repetir

V4.4 aporta referencias de UX Cocina, no ofrece SDS ni CAS/owner durable. Reutilizar B3B0 y codecs originales byte-for-byte, sin alterar el layout, instanciar ledger/constructor mutante, regenerar el journal ni reejecutar las 14 pruebas B3B0 sin cambio real. Diferencial B3B1A agrega sólo *interpretación tipada inerte* de tres records y comprobaciones de identidad/sequence.

## B3 — investigación, alternativas y elección

- **USAR** `MaintenanceRecordEnvelope`, tres `decode` versionados y `MaintenancePathIdentity.sha256Hex` sin duplicar formatos.
- **ADAPTAR** lectura SDS/NOFOLLOW de B3B0 ya certificada para recuperar bytes y verificar `record.sequence == decoded.sequence`; fail-closed ante tampering/absent root sin crear nada.
- **DESCARTAR** acceso directo `DurableRecordDirectory`, `FileActiveGenerationPointer`, `FileBootstrapJournal` y `FileStorageGenerationLayout` en la capa de observación; son constructores con efectos. También descartar decodificar marker raw como envelope, duplicar parser Ticket privado o pasar bool/callback `canActivate` y conceder owner por un DTO tipado.
- **DECISIÓN**: primera subunidad B3B1A tipa exclusivamente pointer FULL, journal para operationId explícito y descriptor de generationId explícito. Más adelante B3B1B valida marker raw, ticket/INTENT canonical y scan de **todas** las operaciones. B3B1C une esos datos al owner; B3C scopes efímeros, D2B1 migración C4J1 después.

## B4 — frontera exacta y definición de terminado

**Unidad aislada GO condicional:** `S4_W05_A3A1C4J2S1B1D2B0B3B1A_TYPED_CORE_RECORDS_DEV`.
API interna propuesta: `FileSql16DevTypedCoreRecordsReader(root)` con `readPointerFull(): ActiveGenerationPointer?`, `readJournal(operation: MaintenanceOperationId): PersistedBootstrapJournal?`, `readDescriptor(generation: StorageGenerationId): StorageGenerationDescriptor?`. Cada llamada reutiliza B3B0 y codecs V5, exige `sequence` igual al record; descriptor exactamente sequence 1; entry.operationId y descriptor.generationId igual al parámetro. No retorna autoridad, canal, permiso ni flags PRE/POST. La ausencia puede devolver null (no equivale a validar root). Un journal cerrado o una fase singular no prueban consistencia global.

**Tres rutas únicas propuestas para B6 después de guard documental y READY:**
1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevTypedCoreRecordsReader.kt`
2. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevTypedCoreRecordsT2Test.kt`
3. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0b3b1a-typed-core-records.yml`

Pruebas nuevas JUnit Linux/JDK21: pointer full round-trip, full seq mismatch, pointer missing; journal valid multi-secuencia, operation mismatch, journal sequence mismatch, missing operation; descriptor valid, generation mismatch, descriptor seq !=1, missing generation; corrupt envelope/ symlink inherits fail-closed; inmutabilidad de árbol en reads exitosos y negativos. CI debe comprobar nombres exactos, XML original, `failures=errors=skipped=0`, artifact, SHA y guard. No afirmar 14/14 por anticipado ni tocar suites B3B0 certificadas.

## B5 — auditoría adversarial y NO-GO global

- **B3B1A B5: GO CONDICIONAL sólo para tres rutas anteriores** bajo JDK21/Linux DEV, una vez guard documental SUCCESS y permiso individual READY exact3; sin `CREATE`, `createDirectories`, FileLock, `FileSql16WalIntentLedger`, C4J1, APIs externas o modificación de codecs certificados. STOP si el código necesita tocar B3B0 o ledger; emitir nuevo diferencial de esa dependencia antes de ampliar scope.
- **B3B1/B3B global: NO-GO B6 integral**; incompletos ticket J1 e INTENT con checksum, marker raw, revisión de TODOS los journal operations, consistencia cross-record, owner-bound PRE/POST, ABA/revocation, SQLITE WAL/Android, CAS/Apply. No utilizar este GO B3B1A para activar SQL16.
- Antes de cambiar código: guard documental de este SHA, nuevo permiso exacto y preflight; después, writer CAS por HEAD, B6, CI original, B7 independiente, consume permiso, guard y release writer. Ningún permiso heredado.
- Restricciones: V2 productiva, SQL16 ACTIVE, Auto/Noche, pagos, stock real, Apply, G15 físico OFF; `main` y V4.4 intocados, sin APIs pagas, ISO/IRAM.
