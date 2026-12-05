package ar.com.faro.v5.maintenance

import java.nio.file.Path

/**
 * Technical setup only. The Android launcher supplies the expected values from its
 * independently packaged, synthetic-only manifest and protects the returned pin.
 * This neither issues an owner grant nor opens any business store.
 */
object Sql16DevSyntheticEnrollment {
    class Expected(
        val operation: MaintenanceOperationId,
        val pointer: ActiveGenerationPointer,
        val seal: String,
    ) {
        init { require(HEX.matches(seal)) }
    }

    fun enrollFresh(
        root: Path, owner: FileSql16DevRootLeaseOwner, expected: Expected,
    ): String {
        val image = Sql16DevBootstrapImage.Result(root, expected.seal)
        Sql16DevBootstrapImage.requirePristine(image)
        val original = checkNotNull(FileSql16DevExistingRecordSnapshotReader(root)
            .readOriginalJ1TicketAndIntentDevOnly(expected.operation))
        check(expected.pointer == ActiveGenerationPointer(
            Math.addExact(original.origin.sequence, 1L), original.target,
        ))
        check(owner.executeBootstrapCutoverDevOnly(image, expected.operation).selected == expected.pointer)
        check(owner.reserveBootstrapMaterialFenceDevOnly(image, expected.operation, expected.pointer) == expected.pointer)
        return owner.materialTargetPinDevOnly(image, expected.operation, expected.pointer)
    }

    fun verify(
        root: Path, owner: FileSql16DevRootLeaseOwner, expected: Expected, externallyRecordedPin: String,
    ) {
        require(HEX.matches(externallyRecordedPin))
        val image = Sql16DevBootstrapImage.Result(root, expected.seal)
        check(owner.materialTargetPinDevOnly(image, expected.operation, expected.pointer,
            externallyRecordedPin) == externallyRecordedPin)
        check(FileActiveGenerationPointer(root).read() == expected.pointer)
    }

    private val HEX = Regex("[a-f0-9]{64}")
}
