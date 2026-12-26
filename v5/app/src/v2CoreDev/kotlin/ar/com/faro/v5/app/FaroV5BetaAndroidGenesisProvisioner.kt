package ar.com.faro.v5.app

import android.content.Context
import ar.com.faro.v5.generation.FaroV5BetaAndroidGenesisStage
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.BetaGenesisInstallRequest
import ar.com.faro.v5.maintenance.FileBetaGenesisFirstPointer
import ar.com.faro.v5.maintenance.FileBetaGenesisRootCustodian

/** Explicit request only; never invoked by a launcher or domain owner. A selected
 * first pointer is parked evidence, not SQL16 ACTIVE or material authority. */
internal object FaroV5BetaAndroidGenesisProvisioner {
    fun buildFreshDev(context: Context, expected: BetaGenesisInstallRequest,
        gate: SingleProcessMaterialWriteGate, finishedAtMillis: Long): FileBetaGenesisRootCustodian.SealEvidence {
        FaroV5BetaAndroidGenesisIdentity.createFreshDev(context, expected)
        val proof = FaroV5BetaAndroidGenesisIdentity.platformDev(context, expected)
        return FaroV5BetaAndroidGenesisStage.buildAndSealDev(proof, gate, finishedAtMillis)
    }

    fun selectSealedDev(context: Context, expected: BetaGenesisInstallRequest,
        gate: SingleProcessMaterialWriteGate): FileBetaGenesisFirstPointer.Evidence =
        FileBetaGenesisFirstPointer.selectAndroidDev(FaroV5BetaAndroidGenesisIdentity.platformDev(context, expected), gate)

    fun recoverSelectionDev(context: Context, expected: BetaGenesisInstallRequest,
        gate: SingleProcessMaterialWriteGate): FileBetaGenesisFirstPointer.Evidence =
        FileBetaGenesisFirstPointer.recoverAndroidDev(FaroV5BetaAndroidGenesisIdentity.platformDev(context, expected), gate)
}
