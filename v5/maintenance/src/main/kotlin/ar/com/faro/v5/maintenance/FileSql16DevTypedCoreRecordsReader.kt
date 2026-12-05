package ar.com.faro.v5.maintenance

import java.nio.file.Path

/**
 * B3B1A: inert DEV/Linux/JDK21 typed views over existing durable envelopes.
 *
 * The only filesystem reader is B3B0, which uses SecureDirectoryStream and
 * NOFOLLOW_LINKS; no constructors that create records, no writer, CAS,
 * root lease, PRE/POST authority, journal mutation or SQL16 activation.
 * In particular this is NOT a proof about ALL journal operations or any
 * J1 ticket/INTENT, SQLite/WAL, Android or adversarial concurrent ABA.
 */
internal class FileSql16DevTypedCoreRecordsReader(root: Path) {
    private val records = FileSql16DevExistingRecordSnapshotReader(root)

    fun readPointerFull(): ActiveGenerationPointer? {
        val durable = records.readLatest(
            FileSql16DevExistingRecordSnapshotReader.Area.ACTIVE, "active"
        ) ?: return null
        return decodePointer(durable)
    }

    data class ObservedPointer(
        val pointer: ActiveGenerationPointer,
        val identity: FileSql16DevExistingRecordSnapshotReader.ActiveRecordIdentity,
    )

    fun readPointerWithIdentity(): ObservedPointer? {
        val observed = records.readActiveRecordWithIdentity() ?: return null
        return ObservedPointer(decodePointer(observed.durable), observed.identity)
    }

    private fun decodePointer(durable: DurableRecord): ActiveGenerationPointer {
        val decoded = ActiveGenerationPointerCodec.decode(durable.bytes)
        check(decoded.sequence == durable.sequence) {
            "B3B1A full active pointer record sequence mismatch"
        }
        return decoded
    }

    /** One explicitly supplied operation only: NOT a scan of all journals. */
    fun readJournal(
        operation: MaintenanceOperationId,
    ): PersistedBootstrapJournal? {
        val prefix = "journal-" + MaintenancePathIdentity.sha256Hex(operation.value)
        val durable = records.readLatest(
            FileSql16DevExistingRecordSnapshotReader.Area.JOURNAL, prefix
        ) ?: return null
        val decoded = BootstrapJournalCodec.decode(durable.bytes)
        check(decoded.sequence == durable.sequence && decoded.entry.operationId == operation) {
            "B3B1A journal sequence or operation identity mismatch"
        }
        return decoded
    }

    /** The V5 descriptor is immutable at record sequence one. Format marker
     * uses a DIFFERENT raw byte format and is deliberately out of scope.
     */
    fun readDescriptor(
        generation: StorageGenerationId,
    ): StorageGenerationDescriptor? {
        val durable = records.readLatest(
            FileSql16DevExistingRecordSnapshotReader.Area.GENERATION,
            "descriptor", generation
        ) ?: return null
        check(durable.sequence == 1L) {
            "B3B1A generation descriptor must be immutable at sequence one"
        }
        val decoded = StorageGenerationDescriptorCodec.decode(durable.bytes)
        check(decoded.generationId == generation) {
            "B3B1A descriptor generation identity mismatch"
        }
        return decoded
    }
}
