package ar.com.faro.v5.evidence

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.execSQL
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import ar.com.faro.v5.kernel.contracts.MaterialWriteGate
import ar.com.faro.v5.kernel.contracts.CapabilityId
import ar.com.faro.v5.kernel.contracts.ContractExposure
import ar.com.faro.v5.kernel.contracts.ExecutionProfile
import ar.com.faro.v5.kernel.contracts.ExecutorId
import ar.com.faro.v5.kernel.contracts.IdempotencyKey
import ar.com.faro.v5.kernel.contracts.OperationBindingDescriptor
import ar.com.faro.v5.kernel.contracts.OperationContractDescriptor
import ar.com.faro.v5.kernel.contracts.OperationExecutionPort
import ar.com.faro.v5.kernel.contracts.OperationId
import ar.com.faro.v5.kernel.contracts.PayloadFingerprint
import ar.com.faro.v5.kernel.contracts.PreparedOperation
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.UUID

@JvmInline
value class CommercialProductKey(val value: String) {
    init {
        require(value.isNotBlank()) { "commercial product key must not be blank" }
        require(value == value.trim()) { "commercial product key must be canonical" }
        require(value.length <= 160) { "commercial product key is too long" }
    }
}

@JvmInline
value class CommercialMerchant(val value: String) {
    init {
        require(value.isNotBlank()) { "commercial merchant must not be blank" }
        require(value == value.trim()) { "commercial merchant must be canonical" }
        require(value.length <= 160) { "commercial merchant is too long" }
    }
}

@JvmInline
value class CommercialCurrencyCode(val value: String) {
    init {
        require(value.matches(Regex("[A-Z]{3}"))) {
            "commercial currency code must be exactly three uppercase ASCII letters"
        }
    }
}

@JvmInline
value class CommercialEvidenceId(val value: String) {
    init {
        require(value.isNotBlank()) { "commercial evidence id must not be blank" }
    }
}

enum class CommercialEvidenceSourceKind {
    MANUAL,
    TOOL,
    IMPORT,
}

data class CommercialPriceObservation(
    val productKey: CommercialProductKey,
    val merchant: CommercialMerchant,
    val currencyCode: CommercialCurrencyCode,
    val amountMinor: Long,
    val sourceKind: CommercialEvidenceSourceKind,
    val sourceRef: String,
    val observedAtEpochMillis: Long?,
) {
    init {
        require(amountMinor > 0L) { "observed commercial price must be positive" }
        require(sourceRef.isNotBlank()) { "commercial evidence source ref must not be blank" }
        require(sourceRef.length <= 1024) { "commercial evidence source ref is too long" }
        require(observedAtEpochMillis == null || observedAtEpochMillis >= 0L) {
            "commercial observed time must be non-negative"
        }
    }
}

data class CommercialEvidenceRecord(
    val evidenceId: CommercialEvidenceId,
    val idempotencyKey: IdempotencyKey,
    val payloadFingerprint: PayloadFingerprint,
    val observation: CommercialPriceObservation,
    val acquiredAtEpochMillis: Long,
) {
    init {
        require(acquiredAtEpochMillis >= 0L) {
            "commercial evidence acquisition time must be non-negative"
        }
    }
}

sealed interface CommercialEvidenceRecordOutcome {
    data class Committed(
        val record: CommercialEvidenceRecord,
        val replayed: Boolean,
    ) : CommercialEvidenceRecordOutcome

    data class RejectedIdentityConflict(
        val existing: CommercialEvidenceRecord,
        val idempotencyKey: IdempotencyKey,
    ) : CommercialEvidenceRecordOutcome
}

sealed interface CommercialEvidenceExecution {
    data class Applied(
        val outcome: CommercialEvidenceRecordOutcome,
    ) : CommercialEvidenceExecution

    data object RejectedContract : CommercialEvidenceExecution
    data object RejectedDependency : CommercialEvidenceExecution
    data object RejectedPayload : CommercialEvidenceExecution
}

object CommercialEvidenceOperations {
    val CAPABILITY_ID = CapabilityId("N-034")
    val EXECUTOR_ID = ExecutorId("commercial-evidence")
    val RECORD = OperationId("commercial.evidence.record")
    val PRICE_HISTORY_READ = OperationId("commercial.price_history.read")
}

object CommercialEvidencePayload {
    const val FORMAT_ID = "commercial.evidence.record.v1"
    const val MAX_PAYLOAD_BYTES = 4096

    fun payload(
        observation: CommercialPriceObservation,
    ): ar.com.faro.v5.kernel.contracts.CanonicalPayload {
        val bytes = ByteArrayOutputStream().use { buffer ->
            DataOutputStream(buffer).use { output ->
                output.writeInt(1)
                output.writeUTF(observation.productKey.value)
                output.writeUTF(observation.merchant.value)
                output.writeUTF(observation.currencyCode.value)
                output.writeLong(observation.amountMinor)
                output.writeUTF(observation.sourceKind.name)
                output.writeUTF(observation.sourceRef)
                output.writeBoolean(observation.observedAtEpochMillis != null)
                observation.observedAtEpochMillis?.let(output::writeLong)
            }
            buffer.toByteArray()
        }
        require(bytes.size <= MAX_PAYLOAD_BYTES) {
            "commercial evidence payload exceeds bound"
        }
        return ar.com.faro.v5.kernel.contracts.CanonicalPayload.fromEncoded(
            FORMAT_ID,
            bytes,
        )
    }

    fun decode(
        payload: ar.com.faro.v5.kernel.contracts.CanonicalPayload,
    ): CommercialPriceObservation? {
        if (payload.formatId != FORMAT_ID || payload.size > MAX_PAYLOAD_BYTES) {
            return null
        }
        return runCatching {
            DataInputStream(ByteArrayInputStream(payload.copyBytes())).use { input ->
                require(input.readInt() == 1)
                val observation = CommercialPriceObservation(
                    productKey = CommercialProductKey(input.readUTF()),
                    merchant = CommercialMerchant(input.readUTF()),
                    currencyCode = CommercialCurrencyCode(input.readUTF()),
                    amountMinor = input.readLong(),
                    sourceKind = CommercialEvidenceSourceKind.valueOf(input.readUTF()),
                    sourceRef = input.readUTF(),
                    observedAtEpochMillis =
                        if (input.readBoolean()) input.readLong() else null,
                )
                require(input.available() == 0) {
                    "commercial evidence payload has trailing bytes"
                }
                observation
            }
        }.getOrNull()
    }
}

class CommercialEvidenceStore(
    fileName: String,
    driver: SQLiteDriver = BundledSQLiteDriver(),
    private val clock: () -> Long = System::currentTimeMillis,
    private val evidenceIdFactory: () -> CommercialEvidenceId = {
        CommercialEvidenceId("evidence-" + UUID.randomUUID())
    },
    private val materialWriteGate: MaterialWriteGate? = null,
    /** Explicit opt-in only for isolated STAGED Evidence2 testing. Not wired to active graphs. */
    private val stagedTypedTermsV2: Boolean = false,
    /** Separate DEV-only opt-in: legacy .backup must remain fail-closed on Evidence2. */
    private val stagedSemanticBackupV2: Boolean = false,
) : AutoCloseable {
    private val lock = Any()
    /** Opt-in staged V2: the host must inject its single shared gate. */
    private fun <T> withMaterialAdmission(block: () -> T): T =
        materialWriteGate?.withMaterialWrite(block) ?: block()
    private val connection: SQLiteConnection = driver.open(fileName).let { opened ->
        if (driver is BundledSQLiteDriver) opened.trackBundledResources() else opened
    }
    private var closed = false

    val maintenance: CommercialEvidenceMaintenancePort =
        CommercialEvidenceMaintenancePort(::inspectForMaintenance)

    val semanticMigration: CommercialEvidenceSemanticMigrationPort =
        object : CommercialEvidenceSemanticMigrationPort {
            override fun snapshot(): List<CommercialEvidenceMigrationRecord> =
                readSemanticMigrationSnapshot()

            override fun importFresh(
                records: List<CommercialEvidenceMigrationRecord>,
            ): List<CommercialEvidenceMigrationRecord> =
                importFreshSemanticMigration(records)
        }

    val backup: CommercialEvidenceBackupPort =
        object : CommercialEvidenceBackupPort {
            override fun snapshot(): CommercialEvidenceBackupSnapshot =
                readBackupSnapshot()

            override fun restoreOrVerify(
                snapshot: CommercialEvidenceBackupSnapshot,
            ): CommercialEvidenceBackupSnapshot = restoreOrVerifyBackup(snapshot)
        }

    /**
     * Isolated lossless schema2 backup. Deliberately NOT wired into FBS1/FBS2,
     * semantic migration, portability, or any ACTIVE generation owner.
     */
    val stagedTypedBackup: CommercialEvidenceStagedTypedBackupPort =
        object : CommercialEvidenceStagedTypedBackupPort {
            override fun snapshot(): CommercialEvidenceStagedTypedBackupSnapshot =
                readStagedTypedBackupSnapshot()

            override fun restoreOrVerify(
                snapshot: CommercialEvidenceStagedTypedBackupSnapshot,
            ): CommercialEvidenceStagedTypedBackupSnapshot =
                restoreOrVerifyStagedTypedBackup(snapshot)
        }

    val portability: CommercialEvidencePortabilityPort =
        CommercialEvidencePortabilityPort(::readPortabilitySnapshot)

    /** Explicit STAGED-only H1 read; not attached to JSON export or active graph. */
    val stagedTypedPortability: CommercialEvidenceStagedTypedPortabilityPort =
        CommercialEvidenceStagedTypedPortabilityPort(::readStagedTypedPortabilitySnapshot)

    init {
        try {
            require(!stagedSemanticBackupV2 || stagedTypedTermsV2) {
                "schema2 semantic backup opt-in requires explicit staged Evidence2"
            }
            withMaterialAdmission {
                synchronized(lock) {
                    configure(fileName)
                    initializeSchema()
                }
            }
        } catch (failure: Throwable) {
            try {
                connection.close()
            } catch (cleanupFailure: Throwable) {
                if (cleanupFailure !== failure) failure.addSuppressed(cleanupFailure)
            }
            throw failure
        }
    }

    fun record(
        observation: CommercialPriceObservation,
        idempotencyKey: IdempotencyKey,
        payloadFingerprint: PayloadFingerprint,
    ): CommercialEvidenceRecordOutcome = withMaterialAdmission { synchronized(lock) {
        checkOpen()
        check(!stagedTypedTermsV2) { "schema2 writes require typed terms and a separate contract" }

        findByIdempotencyKey(idempotencyKey)?.let { existing ->
            return@synchronized if (existing.payloadFingerprint == payloadFingerprint) {
                CommercialEvidenceRecordOutcome.Committed(
                    record = existing,
                    replayed = true,
                )
            } else {
                CommercialEvidenceRecordOutcome.RejectedIdentityConflict(
                    existing = existing,
                    idempotencyKey = idempotencyKey,
                )
            }
        }

        val acquiredAt = clock()
        require(acquiredAt >= 0L) {
            "commercial evidence acquisition clock returned a negative value"
        }
        val record = CommercialEvidenceRecord(
            evidenceId = evidenceIdFactory(),
            idempotencyKey = idempotencyKey,
            payloadFingerprint = payloadFingerprint,
            observation = observation,
            acquiredAtEpochMillis = acquiredAt,
        )

        connection.execSQL("BEGIN IMMEDIATE TRANSACTION")
        try {
            insert(record)
            connection.execSQL("COMMIT TRANSACTION")
        } catch (failure: Throwable) {
            runCatching { connection.execSQL("ROLLBACK TRANSACTION") }
            throw failure
        }

        CommercialEvidenceRecordOutcome.Committed(
            record = record,
            replayed = false,
        )
    } }


    /**
     * Isolated STAGED Evidence2 only. The legacy row and its typed terms are
     * committed atomically. No active-generation opener exposes this method.
     */
    fun recordWithTypedTerms(
        observation: CommercialPriceObservation,
        terms: CommercialEvidenceTypedTerms,
        idempotencyKey: IdempotencyKey,
        payloadFingerprint: PayloadFingerprint,
    ): CommercialEvidenceRecordOutcome = withMaterialAdmission { synchronized(lock) {
        checkOpen()
        check(stagedTypedTermsV2 && readSchemaVersion() == 2) {
            "typed commercial terms require explicit staged Evidence2"
        }
        findByIdempotencyKey(idempotencyKey)?.let { existing ->
            val savedTerms = readTypedTerms(existing.evidenceId) ?: CommercialEvidenceTypedTerms.UNKNOWN
            return@synchronized if (existing.payloadFingerprint == payloadFingerprint &&
                savedTerms == terms) {
                CommercialEvidenceRecordOutcome.Committed(existing, replayed = true)
            } else {
                CommercialEvidenceRecordOutcome.RejectedIdentityConflict(existing, idempotencyKey)
            }
        }
        val acquiredAt = clock()
        require(acquiredAt >= 0L)
        val record = CommercialEvidenceRecord(
            evidenceId = evidenceIdFactory(),
            idempotencyKey = idempotencyKey,
            payloadFingerprint = payloadFingerprint,
            observation = observation,
            acquiredAtEpochMillis = acquiredAt,
        )
        connection.execSQL("BEGIN IMMEDIATE TRANSACTION")
        try {
            insert(record)
            insertTypedTerms(record.evidenceId, terms)
            connection.execSQL("COMMIT TRANSACTION")
        } catch (failure: Throwable) {
            runCatching { connection.execSQL("ROLLBACK TRANSACTION") }
            throw failure
        }
        CommercialEvidenceRecordOutcome.Committed(record, replayed = false)
    } }

    /** A missing Evidence row returns null; a legacy v1 row returns UNKNOWN. */
    fun typedTermsFor(evidenceId: CommercialEvidenceId): CommercialEvidenceTypedTerms? =
        synchronized(lock) {
            checkOpen()
            check(stagedTypedTermsV2 && readSchemaVersion() == 2)
            val exists = connection.prepare(
                "SELECT 1 FROM commercial_evidence WHERE evidence_id = ?"
            ).use { st ->
                st.bindText(1, evidenceId.value)
                st.step()
            }
            if (!exists) null
            else readTypedTerms(evidenceId) ?: CommercialEvidenceTypedTerms.UNKNOWN
        }

    private fun insertTypedTerms(id: CommercialEvidenceId, terms: CommercialEvidenceTypedTerms) {
        connection.prepare(
            """
            INSERT INTO commercial_evidence_quote_terms(
                evidence_id, terms_fingerprint, locality_kind, locality_code,
                issued_at_epoch_millis, valid_from_epoch_millis, valid_until_epoch_millis,
                presentation_quantity_thousandths, presentation_unit, pack_count,
                payment_method, eligibility, conditions, promotion_kind, promotion_value,
                promotion_source_ref
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent()
        ).use { st ->
            fun nullableText(index: Int, value: String?) {
                if (value == null) st.bindNull(index) else st.bindText(index, value)
            }
            fun nullableLong(index: Int, value: Long?) {
                if (value == null) st.bindNull(index) else st.bindLong(index, value)
            }
            st.bindText(1, id.value)
            st.bindText(2, terms.fingerprint())
            st.bindText(3, terms.localityKind.name)
            nullableText(4, terms.localityCode)
            nullableLong(5, terms.issuedAtEpochMillis)
            nullableLong(6, terms.validFromEpochMillis)
            nullableLong(7, terms.validUntilEpochMillis)
            nullableLong(8, terms.presentationQuantityThousandths)
            nullableText(9, terms.presentationUnit?.name)
            nullableLong(10, terms.packCount?.toLong())
            st.bindText(11, terms.paymentMethod.name)
            st.bindText(12, terms.eligibility.name)
            nullableText(13, terms.conditions)
            st.bindText(14, terms.promotionKind.name)
            nullableLong(15, terms.promotionValue)
            nullableText(16, terms.promotionSourceRef)
            st.step()
        }
    }

    private fun readTypedTerms(id: CommercialEvidenceId): CommercialEvidenceTypedTerms? =
        connection.prepare(
            """
            SELECT terms_fingerprint, locality_kind, locality_code,
                   issued_at_epoch_millis, valid_from_epoch_millis, valid_until_epoch_millis,
                   presentation_quantity_thousandths, presentation_unit, pack_count,
                   payment_method, eligibility, conditions, promotion_kind,
                   promotion_value, promotion_source_ref
            FROM commercial_evidence_quote_terms WHERE evidence_id = ?
            """.trimIndent()
        ).use { st ->
            st.bindText(1, id.value)
            if (!st.step()) return@use null
            val terms = CommercialEvidenceTypedTerms(
                localityKind = CommercialLocalityKind.valueOf(st.getText(1)),
                localityCode = if (st.isNull(2)) null else st.getText(2),
                issuedAtEpochMillis = if (st.isNull(3)) null else st.getLong(3),
                validFromEpochMillis = if (st.isNull(4)) null else st.getLong(4),
                validUntilEpochMillis = if (st.isNull(5)) null else st.getLong(5),
                presentationQuantityThousandths = if (st.isNull(6)) null else st.getLong(6),
                presentationUnit = if (st.isNull(7)) null else
                    CommercialPresentationUnit.valueOf(st.getText(7)),
                packCount = if (st.isNull(8)) null else st.getLong(8).toInt(),
                paymentMethod = CommercialPaymentMethod.valueOf(st.getText(9)),
                eligibility = CommercialEligibility.valueOf(st.getText(10)),
                conditions = if (st.isNull(11)) null else st.getText(11),
                promotionKind = CommercialPromotionKind.valueOf(st.getText(12)),
                promotionValue = if (st.isNull(13)) null else st.getLong(13),
                promotionSourceRef = if (st.isNull(14)) null else st.getText(14),
            )
            check(st.getText(0) == terms.fingerprint()) {
                "commercial typed terms fingerprint mismatch"
            }
            terms
        }

    fun priceHistory(
        productKey: CommercialProductKey,
        limit: Int = 50,
    ): List<CommercialEvidenceRecord> = synchronized(lock) {
        checkOpen()
        require(limit in 1..200) { "commercial price history limit must be 1..200" }

        buildList {
            connection.prepare(
                """
                SELECT evidence_id,
                       idempotency_key,
                       payload_fingerprint,
                       product_key,
                       merchant,
                       currency_code,
                       amount_minor,
                       source_kind,
                       source_ref,
                       observed_at_epoch_millis,
                       acquired_at_epoch_millis
                FROM commercial_evidence
                WHERE product_key = ?
                ORDER BY COALESCE(
                    observed_at_epoch_millis,
                    acquired_at_epoch_millis
                ) DESC,
                acquired_at_epoch_millis DESC,
                evidence_id DESC
                LIMIT ?
                """.trimIndent()
            ).use { statement ->
                statement.bindText(1, productKey.value)
                statement.bindLong(2, limit.toLong())
                while (statement.step()) {
                    add(statement.toRecord())
                }
            }
        }
    }

    internal fun recordCount(): Long = synchronized(lock) {
        checkOpen()
        connection.prepare(
            "SELECT COUNT(*) FROM commercial_evidence"
        ).use { statement ->
            check(statement.step()) { "commercial evidence count returned no row" }
            statement.getLong(0)
        }
    }

    internal fun integrityCheck(): String = synchronized(lock) {
        checkOpen()
        readIntegrityCheck()
    }

    private fun inspectForMaintenance(): CommercialEvidenceMaintenanceInspection =
        synchronized(lock) {
            checkOpen()
            CommercialEvidenceMaintenanceInspection(
                schemaVersion = readSchemaVersion(),
                integrityHealthy = readIntegrityCheck().equals("ok", ignoreCase = true),
                foreignKeysHealthy = readForeignKeysHealthy(),
                recordCount = readRecordCount(),
            )
        }

    private fun readIntegrityCheck(): String =
        connection.prepare("PRAGMA integrity_check").use { statement ->
            check(statement.step()) { "integrity_check returned no row" }
            statement.getText(0)
        }

    private fun readForeignKeysHealthy(): Boolean =
        connection.prepare("PRAGMA foreign_key_check").use { statement ->
            !statement.step()
        }

    private fun readRecordCount(): Long =
        connection.prepare("SELECT COUNT(*) FROM commercial_evidence").use { statement ->
            check(statement.step()) { "commercial evidence count returned no row" }
            statement.getLong(0)
        }

    private fun readAllRecords(): List<CommercialEvidenceRecord> =
        buildList {
            connection.prepare(
                """
                SELECT evidence_id,
                       idempotency_key,
                       payload_fingerprint,
                       product_key,
                       merchant,
                       currency_code,
                       amount_minor,
                       source_kind,
                       source_ref,
                       observed_at_epoch_millis,
                       acquired_at_epoch_millis
                FROM commercial_evidence
                ORDER BY evidence_id
                """.trimIndent()
            ).use { statement ->
                while (statement.step()) {
                    add(statement.toRecord())
                }
            }
        }

    private fun readSemanticMigrationSnapshot(): List<CommercialEvidenceMigrationRecord> =
        synchronized(lock) {
            checkOpen()
            check(readSchemaVersion() == 1) { "Evidence2 semantic migration requires codec v2" }
            readAllRecords().map(CommercialEvidenceMigrationIdentity::fromStored)
        }

    private fun importFreshSemanticMigration(
        records: List<CommercialEvidenceMigrationRecord>,
    ): List<CommercialEvidenceMigrationRecord> =
        withMaterialAdmission { synchronized(lock) {
            checkOpen()
            check(readSchemaVersion() == 1) { "Evidence2 semantic migration requires codec v2" }
            require(
                records.map { it.sourceIdentityFingerprint }.distinct().size == records.size
            ) {
                "commercial semantic migration cannot contain duplicate source identities"
            }
            val before = inspectForMaintenance()
            check(before.integrityHealthy && before.foreignKeysHealthy) {
                "Commercial Evidence target must be healthy before semantic migration"
            }
            check(before.freshForSemanticMigration) {
                "Commercial Evidence target must be fresh before semantic migration"
            }

            connection.execSQL("BEGIN IMMEDIATE TRANSACTION")
            try {
                records.forEach { source ->
                    insert(CommercialEvidenceMigrationIdentity.toStored(source))
                }
                connection.execSQL("COMMIT TRANSACTION")
            } catch (failure: Throwable) {
                runCatching { connection.execSQL("ROLLBACK TRANSACTION") }
                throw failure
            }

            val after = inspectForMaintenance()
            check(after.integrityHealthy && after.foreignKeysHealthy) {
                "Commercial Evidence target failed post-migration integrity checks"
            }
            readSemanticMigrationSnapshot()
        } }


    /**
     * Preserve the physical ABSENCE of a terms row for legacy evidence,
     * rather than materializing invented UNKNOWN metadata on backup.
     * All reads run under the original owner lock.
     */
    private fun readStagedTypedBackupSnapshot(): CommercialEvidenceStagedTypedBackupSnapshot =
        synchronized(lock) {
            checkOpen()
            check(stagedTypedTermsV2 && readSchemaVersion() == 2) {
                "staged typed backup requires explicit Evidence2 owner"
            }
            check(readIntegrityCheck().equals("ok", ignoreCase = true) &&
                readForeignKeysHealthy()) { "typed backup source integrity failed" }
            check(readRecordCount() <= CommercialEvidenceStagedTypedBackupSnapshot.MAX_RECORDS) {
                "typed backup source exceeds bound"
            }
            CommercialEvidenceStagedTypedBackupSnapshot(
                schemaVersion = 2,
                rows = readAllRecords().map { record ->
                    CommercialEvidenceStagedTypedBackupRow(
                        record = record,
                        terms = readTypedTerms(record.evidenceId),
                    )
                },
            )
        }

    private fun restoreOrVerifyStagedTypedBackup(
        snapshot: CommercialEvidenceStagedTypedBackupSnapshot,
    ): CommercialEvidenceStagedTypedBackupSnapshot =
        withMaterialAdmission { synchronized(lock) {
            checkOpen()
            check(stagedTypedTermsV2 && readSchemaVersion() == 2) {
                "typed backup restore requires explicit staged Evidence2"
            }
            val current = readStagedTypedBackupSnapshot()
            if (current == snapshot) return@synchronized current
            check(current.rows.isEmpty()) {
                "typed backup restore target must be fresh or exactly match source"
            }
            connection.execSQL("BEGIN IMMEDIATE TRANSACTION")
            try {
                snapshot.rows.forEach { row ->
                    insert(row.record)
                    row.terms?.let { insertTypedTerms(row.record.evidenceId, it) }
                }
                connection.execSQL("COMMIT TRANSACTION")
            } catch (failure: Throwable) {
                runCatching { connection.execSQL("ROLLBACK TRANSACTION") }
                throw failure
            }
            val restored = readStagedTypedBackupSnapshot()
            check(restored == snapshot) {
                "typed backup restore verification failed"
            }
            restored
        } }

    private fun readBackupSnapshot(): CommercialEvidenceBackupSnapshot =
        synchronized(lock) {
            checkOpen()
            val version = readSchemaVersion()
            if (version == 2) {
                check(stagedTypedTermsV2 && stagedSemanticBackupV2) {
                    "schema2 semantic backup needs independent staged opt-in"
                }
                val typed = readStagedTypedBackupSnapshot()
                CommercialEvidenceBackupSnapshot(
                    schemaVersion = 2,
                    records = typed.rows.map { it.record },
                    stagedTyped = typed,
                )
            } else {
                check(version == 1) { "unsupported commercial backup schema" }
                CommercialEvidenceBackupSnapshot(
                    schemaVersion = version,
                    records = readAllRecords(),
                )
            }
        }

    private fun readStagedTypedPortabilitySnapshot(): CommercialEvidenceStagedTypedPortabilitySnapshot =
        synchronized(lock) {
            checkOpen()
            check(stagedTypedTermsV2 && readSchemaVersion() == 2) {
                "typed portability requires isolated STAGED Evidence2"
            }
            // The backup reader verifies schema, integrity, FK and typed fingerprints.
            EvidencePortabilityProjection.commercialStagedTyped(readStagedTypedBackupSnapshot())
        }

    private fun readPortabilitySnapshot(): CommercialEvidencePortabilitySnapshot =
        synchronized(lock) {
            checkOpen()
            check(readSchemaVersion() == 1) { "Evidence2 portability requires versioned codec" }
            EvidencePortabilityProjection.commercial(
                schemaVersion = readSchemaVersion(),
                records = readAllRecords(),
            )
        }

    private fun restoreOrVerifyBackup(
        snapshot: CommercialEvidenceBackupSnapshot,
    ): CommercialEvidenceBackupSnapshot =
        withMaterialAdmission { synchronized(lock) {
            checkOpen()
            if (snapshot.schemaVersion == 2) {
                check(stagedTypedTermsV2 && stagedSemanticBackupV2 &&
                    readSchemaVersion() == 2) {
                    "schema2 backup restore requires independently opted-in staged Evidence2"
                }
                val typed = checkNotNull(snapshot.stagedTyped)
                val current = readBackupSnapshot()
                if (current == snapshot) return@synchronized current
                val before = inspectForMaintenance()
                check(before.integrityHealthy && before.foreignKeysHealthy &&
                    before.recordCount == 0L) {
                    "schema2 backup restore target must be healthy and fresh"
                }
                connection.execSQL("BEGIN IMMEDIATE TRANSACTION")
                try {
                    typed.rows.forEach { row ->
                        insert(row.record)
                        row.terms?.let { insertTypedTerms(row.record.evidenceId, it) }
                    }
                    connection.execSQL("COMMIT TRANSACTION")
                } catch (failure: Throwable) {
                    runCatching { connection.execSQL("ROLLBACK TRANSACTION") }
                    throw failure
                }
                val restored = readBackupSnapshot()
                check(restored == snapshot) {
                    "schema2 Commercial backup restore verification failed"
                }
                return@synchronized restored
            }
            check(readSchemaVersion() == 1) { "schema1 restore cannot open schema2" }
            check(snapshot.schemaVersion == SCHEMA_VERSION) {
                "Commercial Evidence backup schema requires explicit migration"
            }
            val current = readBackupSnapshot()
            if (current == snapshot) {
                return@synchronized current
            }
            val before = inspectForMaintenance()
            check(before.integrityHealthy && before.foreignKeysHealthy) {
                "Commercial Evidence restore target must be healthy"
            }
            check(before.recordCount == 0L) {
                "Commercial Evidence restore target must be fresh or exactly match backup"
            }

            connection.execSQL("BEGIN IMMEDIATE TRANSACTION")
            try {
                snapshot.records.forEach(::insert)
                connection.execSQL("COMMIT TRANSACTION")
            } catch (failure: Throwable) {
                runCatching { connection.execSQL("ROLLBACK TRANSACTION") }
                throw failure
            }
            val after = inspectForMaintenance()
            check(after.integrityHealthy && after.foreignKeysHealthy) {
                "Commercial Evidence restore target failed integrity checks"
            }
            val restored = readBackupSnapshot()
            check(restored == snapshot) {
                "Commercial Evidence restore verification failed"
            }
            restored
        } }

    override fun close() = synchronized(lock) {
        if (closed) return@synchronized
        connection.close()
        closed = true
    }

    private fun insert(record: CommercialEvidenceRecord) {
        connection.prepare(
            """
            INSERT INTO commercial_evidence(
                evidence_id,
                idempotency_key,
                payload_fingerprint,
                product_key,
                merchant,
                currency_code,
                amount_minor,
                source_kind,
                source_ref,
                observed_at_epoch_millis,
                acquired_at_epoch_millis
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent()
        ).use { statement ->
            statement.bindText(1, record.evidenceId.value)
            statement.bindText(2, record.idempotencyKey.value)
            statement.bindText(3, record.payloadFingerprint.value)
            statement.bindText(4, record.observation.productKey.value)
            statement.bindText(5, record.observation.merchant.value)
            statement.bindText(6, record.observation.currencyCode.value)
            statement.bindLong(7, record.observation.amountMinor)
            statement.bindText(8, record.observation.sourceKind.name)
            statement.bindText(9, record.observation.sourceRef)
            record.observation.observedAtEpochMillis
                ?.let { statement.bindLong(10, it) }
                ?: statement.bindNull(10)
            statement.bindLong(11, record.acquiredAtEpochMillis)
            statement.step()
        }
    }

    private fun findByIdempotencyKey(
        idempotencyKey: IdempotencyKey,
    ): CommercialEvidenceRecord? =
        connection.prepare(
            """
            SELECT evidence_id,
                   idempotency_key,
                   payload_fingerprint,
                   product_key,
                   merchant,
                   currency_code,
                   amount_minor,
                   source_kind,
                   source_ref,
                   observed_at_epoch_millis,
                   acquired_at_epoch_millis
            FROM commercial_evidence
            WHERE idempotency_key = ?
            """.trimIndent()
        ).use { statement ->
            statement.bindText(1, idempotencyKey.value)
            if (!statement.step()) null else statement.toRecord()
        }

    private fun androidx.sqlite.SQLiteStatement.toRecord(): CommercialEvidenceRecord =
        CommercialEvidenceRecord(
            evidenceId = CommercialEvidenceId(getText(0)),
            idempotencyKey = IdempotencyKey(getText(1)),
            payloadFingerprint = PayloadFingerprint(getText(2)),
            observation = CommercialPriceObservation(
                productKey = CommercialProductKey(getText(3)),
                merchant = CommercialMerchant(getText(4)),
                currencyCode = CommercialCurrencyCode(getText(5)),
                amountMinor = getLong(6),
                sourceKind = CommercialEvidenceSourceKind.valueOf(getText(7)),
                sourceRef = getText(8),
                observedAtEpochMillis = if (isNull(9)) null else getLong(9),
            ),
            acquiredAtEpochMillis = getLong(10),
        )

    private fun configure(fileName: String) {
        connection.execSQL("PRAGMA foreign_keys = ON")
        connection.execSQL("PRAGMA synchronous = FULL")
        if (fileName != ":memory:") {
            connection.prepare("PRAGMA journal_mode = WAL").use { statement ->
                check(statement.step()) { "journal_mode returned no row" }
                check(statement.getText(0).equals("wal", ignoreCase = true)) {
                    "CommercialEvidenceStore requires WAL journal mode"
                }
            }
        }
    }

    private fun initializeSchema() {
        val version = readSchemaVersion()
        check(version in 0..(if (stagedTypedTermsV2) 2 else SCHEMA_VERSION)) {
            "unsupported CommercialEvidenceStore schema version: $version"
        }
        if (version == 0) {
            connection.execSQL("BEGIN IMMEDIATE TRANSACTION")
            try {
                connection.execSQL(
                    """
                    CREATE TABLE commercial_evidence(
                        evidence_id TEXT NOT NULL PRIMARY KEY,
                        idempotency_key TEXT NOT NULL UNIQUE,
                        payload_fingerprint TEXT NOT NULL,
                        product_key TEXT NOT NULL,
                        merchant TEXT NOT NULL,
                        currency_code TEXT NOT NULL
                            CHECK(currency_code GLOB '[A-Z][A-Z][A-Z]'),
                        amount_minor INTEGER NOT NULL CHECK(amount_minor > 0),
                        source_kind TEXT NOT NULL
                            CHECK(source_kind IN ('MANUAL', 'TOOL', 'IMPORT')),
                        source_ref TEXT NOT NULL,
                        observed_at_epoch_millis INTEGER,
                        acquired_at_epoch_millis INTEGER NOT NULL
                            CHECK(acquired_at_epoch_millis >= 0),
                        CHECK(length(trim(evidence_id)) > 0),
                        CHECK(length(trim(idempotency_key)) > 0),
                        CHECK(length(trim(payload_fingerprint)) > 0),
                        CHECK(length(trim(product_key)) BETWEEN 1 AND 160),
                        CHECK(length(trim(merchant)) BETWEEN 1 AND 160),
                        CHECK(length(source_ref) BETWEEN 1 AND 1024),
                        CHECK(
                            observed_at_epoch_millis IS NULL OR
                            observed_at_epoch_millis >= 0
                        )
                    )
                    """.trimIndent()
                )
                connection.execSQL(
                    """
                    CREATE INDEX commercial_evidence_product_history
                    ON commercial_evidence(
                        product_key,
                        observed_at_epoch_millis,
                        acquired_at_epoch_millis
                    )
                    """.trimIndent()
                )
                connection.execSQL("PRAGMA user_version = $SCHEMA_VERSION")
                connection.execSQL("COMMIT TRANSACTION")
            } catch (failure: Throwable) {
                runCatching { connection.execSQL("ROLLBACK TRANSACTION") }
                throw failure
            }
        }

        check(
            connection.prepare(
                """
                SELECT 1
                FROM sqlite_master
                WHERE type = 'table' AND name = 'commercial_evidence'
                """.trimIndent()
            ).use { it.step() }
        ) {
            "CommercialEvidenceStore required table missing"
        }

        if (stagedTypedTermsV2) {
            if (readSchemaVersion() == 1) {
                connection.execSQL("BEGIN IMMEDIATE TRANSACTION")
                try {
                    connection.execSQL(
                        """
                        CREATE TABLE commercial_evidence_quote_terms(
                            evidence_id TEXT NOT NULL PRIMARY KEY
                                REFERENCES commercial_evidence(evidence_id) ON DELETE RESTRICT,
                            terms_fingerprint TEXT NOT NULL,
                            locality_kind TEXT NOT NULL CHECK(locality_kind IN ('UNKNOWN', 'KNOWN')),
                            locality_code TEXT,
                            issued_at_epoch_millis INTEGER,
                            valid_from_epoch_millis INTEGER,
                            valid_until_epoch_millis INTEGER,
                            presentation_quantity_thousandths INTEGER,
                            presentation_unit TEXT,
                            pack_count INTEGER,
                            payment_method TEXT NOT NULL,
                            eligibility TEXT NOT NULL,
                            conditions TEXT,
                            promotion_kind TEXT NOT NULL,
                            promotion_value INTEGER,
                            promotion_source_ref TEXT,
                            CHECK(length(terms_fingerprint) = 64),
                            CHECK(locality_kind = 'KNOWN' OR locality_code IS NULL),
                            CHECK(presentation_quantity_thousandths IS NULL OR
                                  presentation_quantity_thousandths > 0),
                            CHECK(pack_count IS NULL OR pack_count > 0)
                        )
                        """.trimIndent()
                    )
                    connection.execSQL("PRAGMA user_version = 2")
                    connection.execSQL("COMMIT TRANSACTION")
                } catch (failure: Throwable) {
                    runCatching { connection.execSQL("ROLLBACK TRANSACTION") }
                    throw failure
                }
            }
            check(readSchemaVersion() == 2 && connection.prepare(
                "SELECT 1 FROM sqlite_master WHERE type='table' AND name='commercial_evidence_quote_terms'"
            ).use { it.step() }) { "staged Evidence2 required typed terms table missing" }
            check(readIntegrityCheck().equals("ok", ignoreCase = true) &&
                  readForeignKeysHealthy()) { "staged Evidence2 migration integrity failure" }
        }
    }

    private fun checkOpen() {
        check(!closed) { "CommercialEvidenceStore is closed" }
    }

    private fun readSchemaVersion(): Int =
        connection.prepare("PRAGMA user_version").use { statement ->
            check(statement.step()) { "user_version returned no row" }
            statement.getLong(0).toInt()
        }

    private companion object {
        const val SCHEMA_VERSION = 1
    }
}

class CommercialEvidenceRecordExecutor(
    private val store: CommercialEvidenceStore,
    private val canonicalContract: OperationContractDescriptor,
) : OperationExecutionPort {
    init {
        requireCanonicalContract(
            contract = canonicalContract,
            expectedOperation = CommercialEvidenceOperations.RECORD,
            expectedProfile = ExecutionProfile.OBSERVATIONAL_WRITE,
        )
    }

    override val descriptor = OperationBindingDescriptor(
        operationId = canonicalContract.operationId,
        canonicalExecutor = canonicalContract.canonicalExecutor,
        executionProfile = canonicalContract.executionProfile,
    )

    fun execute(
        preparedOperation: PreparedOperation,
    ): CommercialEvidenceExecution {
        if (preparedOperation.contract != canonicalContract) {
            return CommercialEvidenceExecution.RejectedContract
        }
        if (preparedOperation.dependencyStamps.asCanonicalList().isNotEmpty()) {
            return CommercialEvidenceExecution.RejectedDependency
        }
        val observation = CommercialEvidencePayload.decode(preparedOperation.payload)
            ?: return CommercialEvidenceExecution.RejectedPayload

        return CommercialEvidenceExecution.Applied(
            store.record(
                observation = observation,
                idempotencyKey = preparedOperation.idempotencyKey,
                payloadFingerprint = preparedOperation.payloadFingerprint,
            )
        )
    }
}

class CommercialPriceHistoryReadExecutor(
    private val store: CommercialEvidenceStore,
    canonicalContract: OperationContractDescriptor,
) : OperationExecutionPort {
    init {
        requireCanonicalContract(
            contract = canonicalContract,
            expectedOperation = CommercialEvidenceOperations.PRICE_HISTORY_READ,
            expectedProfile = ExecutionProfile.READ_ONLY,
        )
    }

    override val descriptor = OperationBindingDescriptor(
        operationId = canonicalContract.operationId,
        canonicalExecutor = canonicalContract.canonicalExecutor,
        executionProfile = canonicalContract.executionProfile,
    )

    fun execute(
        productKey: CommercialProductKey,
        limit: Int = 50,
    ): List<CommercialEvidenceRecord> =
        store.priceHistory(productKey, limit)
}

private fun requireCanonicalContract(
    contract: OperationContractDescriptor,
    expectedOperation: OperationId,
    expectedProfile: ExecutionProfile,
) {
    require(contract.operationId == expectedOperation) {
        "commercial evidence executor received wrong operation contract"
    }
    require(contract.capabilityId == CommercialEvidenceOperations.CAPABILITY_ID) {
        "commercial evidence executor received wrong capability"
    }
    require(contract.canonicalExecutor == CommercialEvidenceOperations.EXECUTOR_ID) {
        "commercial evidence executor received wrong canonical executor"
    }
    require(contract.executionProfile == expectedProfile) {
        "commercial evidence executor received wrong execution profile"
    }
    require(contract.exposure == ContractExposure.BINDABLE) {
        "commercial evidence slice requires bindable frozen contract"
    }
}
