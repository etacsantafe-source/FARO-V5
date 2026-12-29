@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package ar.com.faro.v5.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.generation.FaroV5BetaAndroidGenesisStage
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.*
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Run three exact native cases in order in one emulator, no owner data. */
@RunWith(AndroidJUnit4::class)
class FaroV5PrivateAlphaFinanceRootApi35Test {
    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val dir get() = ctx.noBackupFilesDir.toPath().toRealPath()
    private val requestFile get() = dir.resolve(FaroV5PrivateAlphaFinanceRoot.REQUEST)
    private fun denied(block: () -> Unit) { assertTrue(runCatching(block).isFailure) }
    private fun count(root: Path, request: BetaGenesisInstallRequest, sql: String): Long =
        FileDevRootLease.acquireExisting(root, FaroV5PrivateAlphaFinanceRoot.materialGate).use {
            val stage = FileStorageGenerationLayout(root).requireStaged(request.descriptor.generationId).directory
            SQLiteDatabase.openDatabase(stage.resolve("reality.db").toString(), null,
                SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
                db.rawQuery(sql, null).use { c -> assertTrue(c.moveToFirst()); c.getLong(0) }
            }
        }

    @Test fun a01EnrollOneRootAndRejectTamper() {
        assertEquals("ar.com.faro.alpha.productbeta", ctx.packageName)
        assertFalse(Files.exists(requestFile))
        denied { FaroV5PrivateAlphaFinanceRoot.inspect(ctx) }
        val enrolled = FaroV5PrivateAlphaFinanceRoot.enroll(ctx)
        assertEquals(5, enrolled.material.schemaFingerprints.size)
        assertEquals(enrolled.request.descriptor.generationId, enrolled.material.material.pointer.generationId)
        assertEquals(1L, enrolled.material.material.pointer.sequence)
        val e = FaroV5BetaAndroidGenesisIdentity.verifyExistingAlphaFinance(ctx, enrolled.request)
        assertEquals(enrolled.identitySha256, e.identitySha256)
        assertEquals(0L, count(e.expectedRoot, enrolled.request, "SELECT count(*) FROM finance_account"))
        assertEquals(0L, count(e.expectedRoot, enrolled.request, "SELECT count(*) FROM finance_entry"))
        assertEquals(0L, count(e.expectedRoot, enrolled.request, "SELECT count(*) FROM execution_receipt"))
        denied { FaroV5PrivateAlphaFinanceRoot.enroll(ctx) }
        denied { FaroV5BetaAndroidGenesisIdentity.platformDev(ctx, enrolled.request) }
        denied {
            BetaGenesisAndroidPlatform.authenticateAlphaFinance(enrolled.request, e.parent, e.anchor,
                e.packageName, e.uid, "0".repeat(64), e.identitySha256, e.key, {}, { _, _ -> },
                Sql16DevNoReplacePublisher { _, _, _, _, _ -> error("no publication") })
        }
        val original = Files.readAllBytes(requestFile)
        try {
            Files.write(requestFile, byteArrayOf(1))
            denied { FaroV5PrivateAlphaFinanceRoot.inspect(ctx) }
            denied { FaroV5PrivateAlphaFinanceRoot.enroll(ctx) }
        } finally { Files.write(requestFile, original) }
        val originalPath = requestFile.resolveSibling("f1a-test-request-hold")
        Files.move(requestFile, originalPath, ATOMIC_MOVE)
        try {
            denied { FaroV5PrivateAlphaFinanceRoot.inspect(ctx) }
            denied { FaroV5PrivateAlphaFinanceRoot.enroll(ctx) }
            Files.createSymbolicLink(requestFile, originalPath)
            try { denied { FaroV5PrivateAlphaFinanceRoot.inspect(ctx) } }
            finally { Files.delete(requestFile) }
        } finally { Files.move(originalPath, requestFile, ATOMIC_MOVE) }
        val record = e.container.resolve(FaroV5BetaAndroidGenesisIdentity.RECORD)
        val recordBytes = Files.readAllBytes(record)
        try {
            val altered = recordBytes.clone()
            altered[altered.lastIndex] = (altered.last().toInt() xor 1).toByte()
            Files.write(record, altered)
            denied { FaroV5PrivateAlphaFinanceRoot.inspect(ctx) }
            denied { FaroV5PrivateAlphaFinanceRoot.enroll(ctx) }
        } finally { Files.write(record, recordBytes) }
        assertEquals(enrolled, FaroV5PrivateAlphaFinanceRoot.inspect(ctx))
        ctx.cacheDir.resolve("faro-f1a-test-original").writeText(
            enrolled.request.installationId + "\n" + enrolled.identitySha256 + "\n" +
                enrolled.material.phaseSha256 + "\n" + android.os.Process.myPid())
    }

    @Test fun a02NewProcessReopensSameRoot() {
        val before = ctx.cacheDir.resolve("faro-f1a-test-original").readLines()
        val observed = FaroV5PrivateAlphaFinanceRoot.inspect(ctx)
        assertEquals(before[0], observed.request.installationId)
        assertEquals(before[1], observed.identitySha256)
        assertEquals(before[2], observed.material.phaseSha256)
        assertNotEquals(before[3].toInt(), android.os.Process.myPid())
        assertEquals(1L, observed.material.material.pointer.sequence)
        denied { FaroV5PrivateAlphaFinanceRoot.enroll(ctx) }
    }

    @Test fun a03OnlyAuthenticatedInterruptedSelectionCanRecover() {
        val gate = SingleProcessMaterialWriteGate()
        val id = UUID.randomUUID().toString()
        val request = BetaGenesisInstallRequest(id, MaintenanceOperationId("alpha-finance-test-interruption"),
            StorageGenerationDescriptor(StorageGenerationId("alpha-f1a-test-" + id), "alpha-finance-test", 1L))
        FaroV5BetaAndroidGenesisIdentity.createFreshAlphaFinance(ctx, request)
        val proof = FaroV5BetaAndroidGenesisIdentity.platformAlphaFinance(ctx, request)
        FaroV5BetaAndroidGenesisStage.buildAndSealAlphaFinance(proof, gate, 2L)
        denied { FileBetaGenesisFirstPointer.recoverAndroidAlphaFinance(proof, gate) }
        denied {
            FileBetaGenesisFirstPointer.selectAndroidAlphaFinanceForTest(proof, gate) {
                if (it == FileBetaGenesisFirstPointer.FixturePoint.AFTER_INTENT) error("injected")
            }
        }
        val recovered = FileBetaGenesisFirstPointer.recoverAndroidAlphaFinance(proof, gate)
        assertEquals(request.descriptor.generationId, recovered.pointer.generationId)
        assertEquals(1L, recovered.pointer.sequence)
        BetaGenesisMaterialPin.certifyAndroidAlphaFinance(proof, gate)
        val phase = BetaGenesisMaterialAdmission.prepareAndroidAlphaFinance(proof, gate)
        assertEquals(phase, BetaGenesisMaterialAdmission.inspectAndroidAlphaFinance(proof, gate))
        // A second valid but foreign alpha identity must never be auto-adopted by the singleton coordinator.
        denied { FaroV5PrivateAlphaFinanceRoot.inspect(ctx) }
    }
}
