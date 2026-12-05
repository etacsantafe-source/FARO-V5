package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.StandardCopyOption.COPY_ATTRIBUTES
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

internal class Sql16DevPointerRootT2Test {
    @TempDir lateinit var sandbox: Path
    private val source = StorageGenerationId("sql15-dev")
    private val target = StorageGenerationId("sql16-dev")

    private fun seed(root: Path) {
        DurableRecordDirectory(root.resolve("bootstrap/active")).publish(
            "active", 1, ActiveGenerationPointerCodec.encode(ActiveGenerationPointer(1, source)),
        )
    }

    @Test fun legacyDeniesDirectAndAliasedReservedRootsButWorksElsewhere() {
        val root = Sql16DevPointerRoot.allocate(sandbox)
        val alias = Files.createSymbolicLink(sandbox.resolve("unexpected-alias"), root)
        for (location in listOf(root, alias)) {
            val legacy = FileActiveGenerationPointer(location)
            assertThrows(IllegalStateException::class.java) { legacy.compareAndSet(null, source) }
            assertNull(legacy.read())
        }
        Files.delete(root.resolve(Sql16DevPointerRoot.MARKER))
        assertThrows(IllegalStateException::class.java) { FileActiveGenerationPointer(alias).compareAndSet(null, source) }
        val legacy = FileActiveGenerationPointer(sandbox.resolve("unmarked-normal"))
        assertEquals(ActiveGenerationPointer(1, source), legacy.compareAndSet(null, source))
    }

    @Test fun removedOrMalformedMarkerCannotAuthorizeAppend() {
        val root = Sql16DevPointerRoot.allocate(sandbox)
        seed(root)
        val gate = SingleProcessMaterialWriteGate()
        val reader = FileSql16DevTypedCoreRecordsReader(root)
        val first = checkNotNull(reader.readPointerWithIdentity())
        FileDevRootLease.acquire(root, gate).use { lease ->
            val appender = Sql16DevExactPointerAppend(root, lease, gate)
            val marker = root.resolve(Sql16DevPointerRoot.MARKER)
            Files.delete(marker)
            assertThrows(NoSuchFileException::class.java) { appender.append(first, target) }
            Files.writeString(marker, "wrong namespace")
            assertThrows(IllegalStateException::class.java) { appender.append(first, target) }
            assertEquals(first, reader.readPointerWithIdentity())
        }
    }

    @Test fun identicalMarkerReplacementAtLinkEdgeStopsPublication() {
        val root = Sql16DevPointerRoot.allocate(sandbox)
        seed(root)
        val gate = SingleProcessMaterialWriteGate()
        val reader = FileSql16DevTypedCoreRecordsReader(root)
        val first = checkNotNull(reader.readPointerWithIdentity())
        val marker = root.resolve(Sql16DevPointerRoot.MARKER)
        FileDevRootLease.acquire(root, gate).use { lease ->
            val appender = Sql16DevExactPointerAppend(root, lease, gate) { point ->
                if (point == Sql16DevExactPointerAppend.FixturePoint.BEFORE_LINK) {
                    val old = Files.move(marker, root.resolve("held-marker"))
                    Files.copy(old, marker, COPY_ATTRIBUTES)
                }
            }
            assertThrows(IllegalStateException::class.java) { appender.append(first, target) }
            assertEquals(first, reader.readPointerWithIdentity())
            assertFalse(Files.exists(root.resolve("bootstrap/active/active-00000000000000000002.bin")))
        }
    }

    @Test fun allocationRefusesAliasedParentAndDoesNotReuseAnExistingRoot() {
        val parent = Files.createDirectory(sandbox.resolve("real-parent"))
        val alias = Files.createSymbolicLink(sandbox.resolve("aliased-parent"), parent)
        assertThrows(IllegalStateException::class.java) { Sql16DevPointerRoot.allocate(alias) }
        val first = Sql16DevPointerRoot.allocate(parent)
        val second = Sql16DevPointerRoot.allocate(parent)
        assertNotEquals(first, second)
        assertNotEquals(Sql16DevPointerRoot.requireProtected(first), Sql16DevPointerRoot.requireProtected(second))
    }
}
