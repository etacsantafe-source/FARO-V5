package ar.com.faro.v5.generation

import ar.com.faro.v5.evidence.CommercialEvidenceStore
import ar.com.faro.v5.evidence.WebEvidenceStore
import ar.com.faro.v5.maintenance.FileStorageGenerationLayout
import ar.com.faro.v5.maintenance.GenerationStoreFiles
import ar.com.faro.v5.maintenance.StorageGenerationDescriptor
import ar.com.faro.v5.maintenance.StorageGenerationId
import ar.com.faro.v5.maintenance.StagedStorageGeneration
import ar.com.faro.v5.store.auxiliary.AuxiliaryDeliveryStore
import ar.com.faro.v5.store.reality.RealityStore
import ar.com.faro.v5.workspace.ConversationWorkspaceStore
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READWRITE
import java.security.MessageDigest
import ar.com.faro.v5.kernel.contracts.AtomicApplyTransactionDecision
import ar.com.faro.v5.kernel.contracts.TransactionId
import ar.com.faro.v5.kernel.contracts.PlanFingerprint
import ar.com.faro.v5.kernel.contracts.PreparedPlanEnvelopeVerificationPort
import ar.com.faro.v5.kernel.contracts.MaterialWriteGate
import ar.com.faro.v5.kernel.contracts.StoreCloseUnverified
import ar.com.faro.v5.kernel.contracts.suppressResourceClose
import androidx.sqlite.execSQL
import java.util.concurrent.atomic.AtomicInteger
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/**
 * Linux/glibc native SQLite T2 only. Android Bionic Termux JVM cannot load
 * the bundled Linux driver: never misclassify that host failure as product.
 */
class FaroV5GenerationStoreGraphV2T2Test {
    @TempDir lateinit var root: Path

    @Test fun exactRealityPreflightAllowsOnlyFiveSixSeven() {
        val fullTables = listOf(
            "profile_state", "apply_attempt", "execution_receipt",
            "reality_outbox", "finance_state", "finance_account",
            "finance_account_opening", "finance_entry",
            "objective_state", "objective_record", "matter_state", "matter_record",
        )
        val baseTables = fullTables.take(8)
        val schema = ar.com.faro.v5.store.reality.StagedSqlitePreflight.Schema(
            GenerationStoreFiles.REALITY, 7, fullTables,
            legacyVersion = 6, legacyTables = fullTables,
            olderLegacyVersion = 5, olderLegacyTables = baseTables,
        )
        assertEquals(fullTables, schema.requiredTables(7))
        assertEquals(fullTables, schema.requiredTables(6))
        assertEquals(baseTables, schema.requiredTables(5))
        assertThrows(IllegalStateException::class.java) { schema.requiredTables(4) }
        assertThrows(IllegalStateException::class.java) { schema.requiredTables(8) }
        assertThrows(IllegalArgumentException::class.java) {
            ar.com.faro.v5.store.reality.StagedSqlitePreflight.Schema(
                GenerationStoreFiles.REALITY, 7, fullTables,
                legacyVersion = 6, legacyTables = fullTables,
                olderLegacyVersion = 6, olderLegacyTables = baseTables,
            )
        }
    }

    @Test fun existingSchemaSixRealityIsAdmittedAndUpgradedToSeven() {
        val staged = stage(root, "reality-schema-six-upgrade")
        materializeFive(staged)
        val file = staged.directory.resolve(GenerationStoreFiles.REALITY)
        // Fixture: preserve all real owner tables but remove ONLY the new
        // nullable commit-time column to reproduce a genuine version-6 file.
        BundledSQLiteDriver().open(file.toString(), SQLITE_OPEN_READWRITE).use { db ->
            db.execSQL(
                "ALTER TABLE execution_receipt DROP COLUMN commit_recorded_at_epoch_millis"
            )
            db.execSQL("PRAGMA user_version = 6")
        }
        FaroV5GenerationStoreGraph.openValidatedV2(staged).use { graph ->
            assertTrue(graph.verifyHealthy())
        }
        BundledSQLiteDriver().open(file.toString(), SQLITE_OPEN_READWRITE).use { db ->
            val version = db.prepare("PRAGMA user_version").use { s ->
                assertTrue(s.step())
                s.getLong(0)
            }
            assertEquals(7L, version)
            val hasTime = db.prepare("PRAGMA table_info(execution_receipt)").use { s ->
                var found = false
                while (s.step()) {
                    if (s.getText(1) == "commit_recorded_at_epoch_millis") {
                        found = true
                    }
                }
                found
            }
            assertTrue(hasTime, "schema6 receipt rows must gain nullable time column")
        }
    }

    @Test fun stagedFiveStorePreflightAcceptsCanonicalAndroidStyleParentAlias() {
        val physicalRoot = Files.createDirectory(root.resolve("physical-app-data"))
        val appAlias = root.resolve("data-user-zero")
        Files.createSymbolicLink(appAlias, physicalRoot)
        val staged = FileStorageGenerationLayout(appAlias).stageWorkspaceV2(
            StorageGenerationDescriptor(
                StorageGenerationId("android-path-alias"), "schema-five-store-1", 4L,
            )
        )
        materializeFive(staged)
        FaroV5GenerationStoreGraph.openValidatedV2(staged).use { graph ->
            assertTrue(graph.verifyHealthy())
            assertEquals("android-path-alias", graph.generationId)
        }
    }

    @Test fun stagedPreflightRejectsFinalDatabaseSymlinkDespiteCanonicalParent() {
        val staged = stage(root, "final-file-symlink")
        materializeFive(staged)
        val original = staged.directory.resolve(GenerationStoreFiles.WORKSPACE)
        val moved = staged.directory.resolve("workspace-sealed-copy.db")
        Files.move(original, moved)
        Files.createSymbolicLink(original, moved.fileName)
        assertThrows(IllegalStateException::class.java) {
            FaroV5GenerationStoreGraph.openValidatedV2(staged).use { }
        }
    }

    @Test fun unverifiedPreparedPlanCannotBeExposedByDefaultFiveStoreOpener() {
        val staged = stage(root, "deny-all-prepared")
        materializePendingPlan(staged)
        assertThrows(IllegalStateException::class.java) {
            FaroV5GenerationStoreGraph.openValidatedV2(staged).use { }
        }
        // No automatic activation or erasure of the quarantined authority.
        assertTrue(Files.exists(staged.directory.resolve(GenerationStoreFiles.WORKSPACE)))
    }

    @Test fun explicitVerifierIsRequiredAndConsultedBeforeExposingPreparedV2Graph() {
        val staged = stage(root, "verified-prepared")
        val envelope = materializePendingPlan(staged)
        val calls = AtomicInteger(0)
        val testOnlyVerifier = PreparedPlanEnvelopeVerificationPort { bytes, fingerprint ->
            calls.incrementAndGet()
            bytes.contentEquals(envelope) && fingerprint == PlanFingerprint("b".repeat(64))
        }
        FaroV5GenerationStoreGraph.openValidatedV2WithPlanVerifier(
            staged, testOnlyVerifier,
        ).use { graph ->
            assertTrue(graph.verifyHealthy())
            assertEquals(1, graph.workspace!!.backup.snapshot().planReviews.size)
            assertEquals("review-one", graph.workspace!!.backup.snapshot().planReviews.single().reviewId)
        }
        assertTrue(calls.get() >= 2, "sealed V2 must verify on open and later read")
    }

    @Test fun falseVerifierRejectsPreparedV2GraphWithoutFallback() {
        val staged = stage(root, "reject-prepared")
        materializePendingPlan(staged)
        assertThrows(IllegalStateException::class.java) {
            FaroV5GenerationStoreGraph.openValidatedV2WithPlanVerifier(
                staged, PreparedPlanEnvelopeVerificationPort { _, _ -> false },
            ).use { }
        }
    }

    @Test fun fiveStoreV2CanOpenOnlyThroughExplicitGenerationOwner() {
        val staged = stage(root, "valid-five")
        materializeFive(staged)
        FaroV5GenerationStoreGraph.openValidatedV2(staged).use { graph ->
            assertEquals(staged.descriptor.generationId.value, graph.generationId)
            assertNotNull(graph.workspace)
            assertEquals(0L, graph.workspace!!.snapshot().revision)
            assertTrue(graph.verifyHealthy())
        }
        assertTrue(Files.isRegularFile(staged.directory.resolve(GenerationStoreFiles.WORKSPACE)))
    }

    @Test fun validFiveStoreV2IsRejectedByHistoricalFourStoreAppOpener() {
        val staged = stage(root, "v2-fenced")
        materializeFive(staged)
        assertThrows(IllegalStateException::class.java) {
            FaroV5GenerationStoreGraph.open(
                staged.directory, staged.descriptor.generationId.value
            )
        }
        FaroV5GenerationStoreGraph.openValidatedV2(staged).use { graph ->
            assertTrue(graph.verifyHealthy())
        }
    }

    @Test fun incompleteV2NeverCreatesWorkspaceDatabaseOnOwnerOpen() {
        val staged = stage(root, "no-fifth")
        GenerationStoreFiles.LEGACY_V1.forEach {
            Files.createFile(staged.directory.resolve(it))
        }
        assertThrows(IllegalStateException::class.java) {
            FaroV5GenerationStoreGraph.openValidatedV2(staged)
        }
        assertFalse(Files.exists(staged.directory.resolve(GenerationStoreFiles.WORKSPACE)))
    }

    @Test fun uninitializedFifthDatabaseCannotBeImplicitlyUpgraded() {
        val staged = stage(root, "workspace-empty")
        GenerationStoreFiles.WORKSPACE_V2.forEach {
            Files.createFile(staged.directory.resolve(it))
        }
        val file = staged.directory.resolve(GenerationStoreFiles.WORKSPACE)
        assertThrows(IllegalStateException::class.java) {
            FaroV5GenerationStoreGraph.openValidatedV2(staged)
        }
        assertEquals(0L, Files.size(file))
    }

    @Test fun malformedFifthDatabaseDoesNotCreateAnyLegacyAuthority() {
        val staged = stage(root, "workspace-invalid")
        GenerationStoreFiles.WORKSPACE_V2.forEach {
            Files.createFile(staged.directory.resolve(it))
        }
        Files.writeString(staged.directory.resolve(GenerationStoreFiles.WORKSPACE), "corrupt")
        assertThrows(Exception::class.java) {
            FaroV5GenerationStoreGraph.openValidatedV2(staged)
        }
        GenerationStoreFiles.LEGACY_V1.forEach {
            assertEquals(0L, Files.size(staged.directory.resolve(it)))
        }
    }
    /** Byte fingerprints, including sidecars, prove rejection did not mutate the staged set. */
    private fun directoryFingerprint(dir: Path): Map<String, String> =
        Files.list(dir).use { paths ->
            paths.filter { Files.isRegularFile(it) }.toList().associate { file ->
                val digest = MessageDigest.getInstance("SHA-256")
                    .digest(Files.readAllBytes(file))
                    .joinToString("") { "%02x".format(it) }
                file.fileName.toString() to digest
            }
        }

    @Test fun incompleteLegacySchemasFailWithoutWritingOrCreatingSidecars() {
        val storeNames = GenerationStoreFiles.LEGACY_V1
        for ((index, name) in storeNames.withIndex()) {
            val staged = stage(root, "legacy-version-$index")
            materializeFive(staged)
            // Keep SQLite magic header but convert a legacy store into an
            // outdated schema. This used to invoke normal CREATE/MIGRATE.
            val path = staged.directory.resolve(name)
            BundledSQLiteDriver().open(path.toString(), SQLITE_OPEN_READWRITE).use {
                it.prepare("PRAGMA user_version = 0").use { statement -> statement.step() }
            }
            val before = directoryFingerprint(staged.directory)
            assertThrows(IllegalStateException::class.java) {
                FaroV5GenerationStoreGraph.openValidatedV2(staged)
            }
            assertEquals(before, directoryFingerprint(staged.directory), name)
        }
    }

    @Test fun matchingSchemaVersionWithMissingTableFailsBeforeWritableOpen() {
        val staged = stage(root, "missing-table")
        materializeFive(staged)
        val path = staged.directory.resolve(GenerationStoreFiles.COMMERCIAL_EVIDENCE)
        BundledSQLiteDriver().open(path.toString(), SQLITE_OPEN_READWRITE).use {
            it.prepare("DROP TABLE commercial_evidence").use { statement -> statement.step() }
        }
        val before = directoryFingerprint(staged.directory)
        assertThrows(IllegalStateException::class.java) {
            FaroV5GenerationStoreGraph.openValidatedV2(staged)
        }
        assertEquals(before, directoryFingerprint(staged.directory))
    }

    @Test fun schema4MissingPlanReviewTableFailsBeforeAnyWritableOpen() {
        val staged = stage(root, "missing-plan-review")
        materializeFive(staged)
        val path = staged.directory.resolve(GenerationStoreFiles.WORKSPACE)
        BundledSQLiteDriver().open(path.toString(), SQLITE_OPEN_READWRITE).use {
            it.prepare("DROP TABLE workspace_plan_review").use { statement -> statement.step() }
        }
        val before = directoryFingerprint(staged.directory)
        assertThrows(IllegalStateException::class.java) {
            FaroV5GenerationStoreGraph.openValidatedV2(staged)
        }
        assertEquals(before, directoryFingerprint(staged.directory))
    }

    @Test fun schema3WorkspaceIsNotSilentlyMigratedByV2Open() {
        val staged = stage(root, "outdated-workspace")
        materializeFive(staged)
        val path = staged.directory.resolve(GenerationStoreFiles.WORKSPACE)
        BundledSQLiteDriver().open(path.toString(), SQLITE_OPEN_READWRITE).use {
            it.prepare("PRAGMA user_version = 3").use { statement -> statement.step() }
        }
        val before = directoryFingerprint(staged.directory)
        assertThrows(IllegalStateException::class.java) {
            FaroV5GenerationStoreGraph.openValidatedV2(staged)
        }
        assertEquals(before, directoryFingerprint(staged.directory))
    }

    @Test fun uncheckpointedWalSidecarBlocksBeforeAnyStoreOpen() {
        val staged = stage(root, "hot-wal")
        materializeFive(staged)
        val wal = staged.directory.resolve(GenerationStoreFiles.REALITY + "-wal")
        Files.write(wal, byteArrayOf(1, 2, 3))
        val before = directoryFingerprint(staged.directory)
        assertThrows(IllegalStateException::class.java) {
            FaroV5GenerationStoreGraph.openValidatedV2(staged)
        }
        assertEquals(before, directoryFingerprint(staged.directory))
    }
}

private fun stage(root: Path, id: String): StagedStorageGeneration =
    FileStorageGenerationLayout(root).stageWorkspaceV2(
        StorageGenerationDescriptor(
            StorageGenerationId(id), "schema-five-store-1", 4L
        )
    )

private fun materializeFive(staged: StagedStorageGeneration) {
    materializeLegacyStores(staged.directory)
    ConversationWorkspaceStore(staged.directory.resolve(GenerationStoreFiles.WORKSPACE).toString()).use { }
}

private fun materializeLegacyStores(dir: Path) {
    RealityStore(dir.resolve(GenerationStoreFiles.REALITY).toString()).use { }
    CommercialEvidenceStore(dir.resolve(GenerationStoreFiles.COMMERCIAL_EVIDENCE).toString()).use { }
    WebEvidenceStore(dir.resolve(GenerationStoreFiles.WEB_EVIDENCE).toString()).use { }
    AuxiliaryDeliveryStore(dir.resolve(GenerationStoreFiles.AUXILIARY).toString()).use { }
}

/** Inserts a sealed, digest-correct but synthetic prepared plan. The test
 * verifier is not production authorization: only kernel:runtime is trusted.
 */
private fun materializePendingPlan(staged: StagedStorageGeneration): ByteArray {
    materializeFive(staged)
    val envelope = "synthetic-plan-envelope-only-for-verifier-wiring".toByteArray()
    val sha = MessageDigest.getInstance("SHA-256").digest(envelope)
        .joinToString("") { "%02x".format(it) }
    val path = staged.directory.resolve(GenerationStoreFiles.WORKSPACE).toString()
    BundledSQLiteDriver().open(path, SQLITE_OPEN_READWRITE).use { connection ->
        connection.execSQL(
            """INSERT INTO workspace_conversation
               (id, title, activity_ms, pinned, archived, pending_review)
               VALUES ('chat-review', 'Chat review', 1, 0, 0, 1)"""
        )
        connection.prepare(
            """INSERT INTO workspace_plan_review
               (review_id, conversation_id, fingerprint, review_text, review_revision,
                state, envelope, envelope_sha256, transaction_id, receipt_id)
               VALUES ('review-one', 'chat-review', ?, 'Review only', 0,
                       'PENDING', ?, ?, NULL, NULL)"""
        ).use { statement ->
            statement.bindText(1, "b".repeat(64))
            statement.bindBlob(2, envelope)
            statement.bindText(3, sha)
            statement.step()
        }
    }
    return envelope
}

/** Direct observations of the legacy graph lifecycle on Linux with real SQLite. */
class FaroV5GenerationStoreGraphCloseCharacterizationTest {
    @TempDir lateinit var root: Path

    @Test fun normalCloseClosesAllFivePhysicalHandlesAndIsIdempotent() {
        val staged = stage(root, "five-physical-closes")
        materializeFive(staged)
        FaroV5GenerationStoreGraph.openValidatedV2(staged).use { graph ->
            assertEquals(GenerationStoreFiles.WORKSPACE_V2.toSet(), openStoreFiles(staged))
            graph.close()
            assertTrue(openStoreFiles(staged).isEmpty())
            graph.close()
            assertTrue(openStoreFiles(staged).isEmpty())
        }
    }

    @Test fun legacyCloseReturnsWhileRealityRefusesCloseDuringTransaction() {
        val staged = stage(root, "partial-physical-close")
        materializeFive(staged)
        FaroV5GenerationStoreGraph.openValidatedV2(staged).use { graph ->
            graph.reality.run(TransactionId("close-characterization")) {
                val refused = assertThrows(IllegalStateException::class.java) { graph.reality.close() }
                assertEquals("cannot close RealityStore during active transaction", refused.message)
                graph.close()
                assertEquals(setOf(GenerationStoreFiles.REALITY), openStoreFiles(staged))
                AtomicApplyTransactionDecision.Rollback(Unit)
            }
            graph.close()
            assertTrue(openStoreFiles(staged).isEmpty())
        }
        FaroV5GenerationStoreGraph.openValidatedV2(staged).use { assertTrue(it.verifyHealthy()) }
    }

    @Test fun failedOpenClosesWorkspaceAndAllowsRetryWithAcceptedVerifier() {
        val staged = stage(root, "workspace-open-rollback")
        val envelope = materializePendingPlan(staged)
        var called = false
        val rejected = assertThrows(IllegalStateException::class.java) {
            FaroV5GenerationStoreGraph.openValidatedV2WithPlanVerifier(
                staged,
                PreparedPlanEnvelopeVerificationPort { _, _ ->
                    called = true
                    assertEquals(setOf(GenerationStoreFiles.WORKSPACE), openStoreFiles(staged))
                    false
                },
            ).close()
        }
        assertTrue(called)
        assertEquals("Cannot snapshot unverified prepared review", rejected.message)
        assertTrue(openStoreFiles(staged).isEmpty())
        FaroV5GenerationStoreGraph.openValidatedV2WithPlanVerifier(
            staged,
            PreparedPlanEnvelopeVerificationPort { bytes, _ -> bytes.contentEquals(envelope) },
        ).use { assertTrue(it.verifyHealthy()) }
    }

    @Test fun verifiedCloseClosesFiveStoresAndSidecarsAfterRealReopen() {
        val staged = stage(root, "verified-close-five")
        materializeFive(staged)
        FaroV5GenerationStoreGraph.openValidatedV2(staged).use { graph ->
            assertTrue(graph.verifyHealthy())
            assertEquals(GenerationStoreFiles.WORKSPACE_V2.toSet(), openStoreFiles(staged))
            graph.closeVerifiedDev()
            graph.closeVerifiedDev()
            assertTrue(openStoreFiles(staged, includeSidecars = true).isEmpty())
        }
        FaroV5GenerationStoreGraph.openValidatedV2(staged).use { reopened ->
            assertTrue(reopened.verifyHealthy())
            reopened.closeVerifiedDev()
        }
        assertTrue(openStoreFiles(staged, includeSidecars = true).isEmpty())
    }

    @Test fun uncertainVerifiedCloseStaysUnverifiedAfterLegacyCleanup() {
        val staged = stage(root, "verified-close-uncertain")
        materializeFive(staged)
        FaroV5GenerationStoreGraph.openValidatedV2(staged).use { graph ->
            val first = graph.reality.run(TransactionId("reject-verified-close")) {
                val failed = assertThrows(StoreCloseUnverified::class.java) {
                    graph.closeVerifiedDev()
                }
                assertEquals("cannot close RealityStore during active transaction", failed.cause?.message)
                assertEquals(setOf(GenerationStoreFiles.REALITY), openStoreFiles(staged))
                AtomicApplyTransactionDecision.Rollback(failed)
            }
            graph.close()
            assertTrue(openStoreFiles(staged, includeSidecars = true).isEmpty())
            val repeated = assertThrows(StoreCloseUnverified::class.java) { graph.closeVerifiedDev() }
            assertSame(first.cause, repeated.cause)
        }
    }

    @Test fun partialGraphAdmissionRejectionCleansEveryPreviouslyOpenedOwner() {
        val staged = stage(root, "partial-admission")
        materializeFive(staged)
        val failure = IllegalStateException("Web Evidence admission rejected")
        var seen = false
        val gate = object : MaterialWriteGate {
            override fun <T> withMaterialWrite(block: () -> T): T {
                if (GenerationStoreFiles.WEB_EVIDENCE in openStoreFiles(staged)) {
                    assertEquals(
                        GenerationStoreFiles.WORKSPACE_V2.toSet() - GenerationStoreFiles.AUXILIARY,
                        openStoreFiles(staged),
                    )
                    seen = true
                    throw failure
                }
                return block()
            }

            override fun <T> withQuiescedMaterialWrites(block: () -> T): T = block()
        }
        val rejected = assertThrows(IllegalStateException::class.java) {
            FaroV5GenerationStoreGraph.openValidatedV2WithSharedGate(
                staged, PreparedPlanEnvelopeVerificationPort { _, _ -> false }, gate,
            ).close()
        }
        assertTrue(seen)
        assertSame(failure, rejected)
        assertTrue(failure.suppressed.isEmpty())
        assertTrue(openStoreFiles(staged, includeSidecars = true).isEmpty())
        FaroV5GenerationStoreGraph.openValidatedV2(staged).use { assertTrue(it.verifyHealthy()) }
    }

    @Test fun legacyFourStoreGraphClosesThroughItsExistingEntryPoint() {
        val staged = FileStorageGenerationLayout(root).stage(
            StorageGenerationDescriptor(StorageGenerationId("legacy-four"), "legacy-four-store", 4L),
        )
        materializeLegacyStores(staged.directory)
        FaroV5GenerationStoreGraph.open(staged.directory, "legacy-four").use { graph ->
            assertTrue(graph.verifyHealthy())
            assertThrows(IllegalStateException::class.java) { graph.closeVerifiedDev() }
            graph.close()
            assertTrue(openStoreFiles(staged, includeSidecars = true).isEmpty())
        }
    }

    @Test fun partialCleanupAppendsEveryCloseFailureToThePrimary() {
        val primary = IllegalStateException("initialization failed")
        val web = IllegalStateException("failed close 1")
        val workspace = IllegalStateException("failed close 2")
        primary.suppressResourceClose(AutoCloseable { throw web })
        primary.suppressResourceClose(AutoCloseable { throw primary })
        primary.suppressResourceClose(AutoCloseable { throw workspace })
        assertEquals(listOf(web, workspace), primary.suppressed.toList())
    }

    private fun openStoreFiles(
        staged: StagedStorageGeneration,
        includeSidecars: Boolean = false,
    ): Set<String> {
        val names = GenerationStoreFiles.WORKSPACE_V2.flatMap { name ->
            if (includeSidecars) listOf(name, name + "-wal", name + "-shm", name + "-journal")
            else listOf(name)
        }
        val directory = staged.directory.toRealPath()
        val stores = names.associateBy(directory::resolve)
        return Files.list(Path.of("/proc/self/fd")).use { descriptors ->
            descriptors.iterator().asSequence().mapNotNull { descriptor ->
                try {
                    stores[Files.readSymbolicLink(descriptor)]
                } catch (_: NoSuchFileException) {
                    // An unrelated JVM descriptor closed during enumeration.
                    null
                }
            }.toSet()
        }
    }
}
