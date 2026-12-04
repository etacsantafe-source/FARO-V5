package ar.com.faro.v5.store.reality

import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.kernel.runtime.BuiltInContractCatalog
import ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier
import ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec
import ar.com.faro.v5.maintenance.FileDevRootLease
import ar.com.faro.v5.workspace.ConversationWorkspaceStore
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

/** Test-only JVM. Never included in the application or exposed to input from the UI. */
internal object RealityW06DevUndoCrashWorker {
    @JvmStatic
    fun main(args: Array<String>) {
        check(args.size == 2)
        val mode = args[0]
        val root = Path.of(args[1]).toRealPath()
        val gate = SingleProcessMaterialWriteGate()
        check(root.fileName.toString().startsWith("faro-w06-undo-stage-"))
        if (mode == "probe") {
            try {
                FileDevRootLease.acquireExisting(root, gate).use { it.requireLive() }
                println("ACQUIRED:" + ProcessHandle.current().pid())
            } catch (unavailable: IllegalStateException) {
                check(unavailable.message == "DEV root lease is occupied")
                println("OCCUPIED:" + ProcessHandle.current().pid())
                Runtime.getRuntime().halt(81)
            }
            return
        }
        check(mode == "before" || mode == "after")
        FileDevRootLease.acquireExisting(root, gate).use { lease ->
            lease.withBorrowed(root, gate) {
                val p = Properties()
                Files.newInputStream(root.resolve("fixture-worker.properties")).use { p.load(it) }
                fun get(key: String): String = checkNotNull(p.getProperty(key))
                val selection = FileDevRootLease.W06UndoStageSelection(
                    get("source"), get("sourceSeq").toLong(), get("target"), get("targetSeq").toLong())
                val witness = lease.issueW06UndoStageWitness(gate, selection, get("pin"))
                val originalReceipt = ExecutionReceipt(ReceiptId(get("sourceReceipt")), TransactionId(get("sourceTx")),
                    PlanFingerprint(get("sourceFp")))
                val sourceReview = ConversationPlanReviewSnapshot(ConversationId(get("sourceChat")), get("sourceReview"),
                    get("sourceToken"), get("sourceRev").toLong(), originalReceipt.planFingerprint, get("sourceText"),
                    ConversationPlanReviewState.COMMITTED, originalReceipt.transactionId, originalReceipt)
                val context = ConversationPlanReviewContext(ConversationId(get("targetChat")), get("targetReview"),
                    get("targetToken"), get("targetRev").toLong(), PlanFingerprint(get("targetFp")))
                val source = RealityW06DevUndoReviewedHost.Source(get("principal"), sourceReview,
                    Files.readAllBytes(root.resolve("fixture-source-envelope.bin")))
                val workspaceFile = root.resolve("stage/workspace.db")
                ConversationWorkspaceStore.withPlanVerifier(workspaceFile.toString(), CanonicalPreparedPlanEnvelopeVerifier).use { ws ->
                    val host = RealityW06DevUndoReviewedHost(witness, gate, selection, ws, BuiltInContractCatalog.create(),
                        PreparedPlanEnvelopeCodec::decode) { ws.snapshot().workspace.activeConversationId == it }
                    val auth = RealityW06DevUndoTransaction.Authorizations(200L, 210L, { 202L },
                        { terms, fact -> terms.original == originalReceipt && fact.purchaseRef == "purchase" },
                        { terms, fact -> terms.fingerprint == context.planFingerprint &&
                            fact.accountId == "cash" && fact.amountMinor == 125L })
                    val result = host.apply(source, context, auth,
                        beforeCommitFixture = {
                            if (mode == "before") haltAt("BEFORE_SQL_COMMIT", 78)
                        },
                        afterSqlCommitFixture = {
                            if (mode == "after") haltAt("AFTER_SQL_COMMIT", 79)
                        })
                    error("Undo worker missed requested halt, outcome=" + result.javaClass.simpleName)
                }
            }
        }
    }

    private fun haltAt(edge: String, code: Int) {
        println(edge + ":" + ProcessHandle.current().pid())
        System.out.flush()
        Runtime.getRuntime().halt(code)
    }
}
