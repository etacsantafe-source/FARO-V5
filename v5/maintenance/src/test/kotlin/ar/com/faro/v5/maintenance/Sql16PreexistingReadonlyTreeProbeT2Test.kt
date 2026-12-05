package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/**
 * S1B1D2B0B1 test-only: structural snapshot of a PREEXISTING DEV read tree.
 * This does not test SQL16 on-device, authenticated PRE/POST, pointer CAS,
 * filesystem atime, hostile processes or a production preflight contract.
 */
class Sql16PreexistingReadonlyTreeProbeT2Test {
    @TempDir lateinit var root: Path

    private data class Entry(
        val relative: String,
        val directory: Boolean,
        val symbolicLink: Boolean,
        val size: Long,
        val fileKey: String,
    )

    private fun prepareTree(
        omitIntent: Boolean = false,
        symbolicActive: Boolean = false,
    ) {
        val bootstrap = Files.createDirectory(root.resolve("bootstrap"))
        val active = bootstrap.resolve("active")
        if (symbolicActive) {
            val target = Files.createDirectory(root.resolve("link-target"))
            Files.createSymbolicLink(active, target)
        } else {
            Files.createDirectory(active)
        }
        Files.createDirectory(bootstrap.resolve("journal"))
        if (!omitIntent) {
            Files.createDirectory(bootstrap.resolve("sql16-wal-intents"))
        }
        Files.createDirectory(root.resolve("generations"))
        Files.createFile(root.resolve("finance9-dev-root.lock"))
    }

    /**
     * Fixture gate ONLY. The product constructors do not call this method.
     * Reject before constructing readers; this proves no implicit mkdir on
     * failure of the test gate, NOT a production rejection guarantee.
     */
    private fun requirePreexistingReadTree() {
        val dirs = listOf(
            root,
            root.resolve("bootstrap"),
            root.resolve("bootstrap/active"),
            root.resolve("bootstrap/journal"),
            root.resolve("bootstrap/sql16-wal-intents"),
            root.resolve("generations"),
        )
        dirs.forEach { path ->
            check(Files.isDirectory(path, NOFOLLOW_LINKS) &&
                !Files.isSymbolicLink(path) &&
                path.toRealPath() == path.toAbsolutePath().normalize()) {
                "S1B1D2B0B1 fixture rejects missing/aliased read directory"
            }
        }
        val lock = root.resolve("finance9-dev-root.lock")
        check(Files.isRegularFile(lock, NOFOLLOW_LINKS) &&
            !Files.isSymbolicLink(lock) && Files.size(lock) == 0L) {
            "S1B1D2B0B1 fixture requires preexisting empty root lock"
        }
    }

    /** Captures names, file types, file keys and sizes; deliberately excludes atime. */
    private fun snapshot(): List<Entry> = Files.walk(root).use { walk ->
        walk.map { path ->
            val attrs = Files.readAttributes(
                path, BasicFileAttributes::class.java, NOFOLLOW_LINKS,
            )
            Entry(
                root.relativize(path).toString(),
                attrs.isDirectory,
                attrs.isSymbolicLink,
                attrs.size(),
                checkNotNull(attrs.fileKey()).toString(),
            )
        }.toList().sortedBy { it.relative }
    }

    @Test
    fun s1b1d2b0b1PreexistingTreeReaderInitializersPreserveEntryIdentity() {
        prepareTree()
        requirePreexistingReadTree()
        val before = snapshot()

        assertNull(FileActiveGenerationPointer(root).read())
        FileSql16WalIntentLedger.acquire(
            root, SingleProcessMaterialWriteGate(), { true },
        ).use { ledger ->
            assertTrue(Files.isDirectory(root.resolve("bootstrap/sql16-wal-intents"),
                NOFOLLOW_LINKS))
        }

        assertEquals(before, snapshot())
        println("S1B1D2B0B1_PREEXISTING_READ_INIT_NO_NEW_ENTRIES_JVM_ONLY")
    }

    @Test
    fun s1b1d2b0b1MissingPreexistingIntentDirFailsTestPreflightWithoutMkdir() {
        prepareTree(omitIntent = true)
        val before = snapshot()
        assertThrows(IllegalStateException::class.java) {
            requirePreexistingReadTree()
        }
        assertFalse(Files.exists(root.resolve("bootstrap/sql16-wal-intents"),
            NOFOLLOW_LINKS))
        assertEquals(before, snapshot())
        println("S1B1D2B0B1_MISSING_INTENT_DIR_REJECTED_BY_TEST_FIXTURE_ONLY")
    }

    @Test
    fun s1b1d2b0b1SymlinkActiveDirRejectedByTestPreflightWithoutConstructor() {
        prepareTree(symbolicActive = true)
        val before = snapshot()
        assertThrows(IllegalStateException::class.java) {
            requirePreexistingReadTree()
        }
        assertTrue(Files.isSymbolicLink(root.resolve("bootstrap/active")))
        assertEquals(before, snapshot())
        println("S1B1D2B0B1_SYMLINK_REJECTED_BY_TEST_FIXTURE_ONLY")
    }
}
