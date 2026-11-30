package ar.com.faro.v5.maintenance

import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/**
 * S1B1D2B0B2A — observation only of replay-fences paths on disposable roots.
 * A PASS documenting a bypass or mkdir does NOT approve production READ_ONLY.
 */
class Sql16ReplayFencePathEffectsT2Test {
    @TempDir lateinit var root: Path

    private val generation = StorageGenerationId("s1b1d2b0b2a-generation")

    private data class Entry(
        val path: String,
        val directory: Boolean,
        val symbolicLink: Boolean,
        val size: Long,
        val fileKey: String,
    )

    private fun snapshot(): List<Entry> = Files.walk(root).use { paths ->
        paths.map { p ->
            val attrs = Files.readAttributes(
                p, BasicFileAttributes::class.java, NOFOLLOW_LINKS,
            )
            Entry(
                root.relativize(p).toString(), attrs.isDirectory,
                attrs.isSymbolicLink, attrs.size(),
                checkNotNull(attrs.fileKey()).toString(),
            )
        }.toList().sortedBy { it.path }
    }

    @Test
    fun s1b1d2b0b2aMissingReplayFenceDirectoryCreatedByRead() {
        Files.createDirectory(root.resolve("bootstrap"))
        val replay = root.resolve("bootstrap/replay-fences")
        assertFalse(Files.exists(replay, NOFOLLOW_LINKS))

        assertFalse(FileGenerationReplayFence(root).isInstalled(
            MaintenanceOperationKind.RESTORE, generation,
        ))
        assertTrue(Files.isDirectory(replay, NOFOLLOW_LINKS))
        Files.newDirectoryStream(replay).use { entries ->
            assertFalse(entries.iterator().hasNext())
        }
        println("S1B1D2B0B2A_REPLAY_READ_CREATES_MISSING_DIRECTORY_DEV")
    }

    @Test
    fun s1b1d2b0b2aPreexistingReplayFenceTreeKeepsIdentityOnRead() {
        val bootstrap = Files.createDirectory(root.resolve("bootstrap"))
        Files.createDirectory(bootstrap.resolve("replay-fences"))
        val before = snapshot()

        assertFalse(FileGenerationReplayFence(root).isInstalled(
            MaintenanceOperationKind.RESTORE, generation,
        ))
        assertEquals(before, snapshot())
        println("S1B1D2B0B2A_REPLAY_READ_PREEXISTING_TREE_STRUCTURALLY_STABLE_DEV")
    }

    @Test
    fun s1b1d2b0b2aSymlinkBootstrapAncestorTraversedByRead() {
        val target = Files.createDirectory(root.resolve("alias-target"))
        val bootstrap = root.resolve("bootstrap")
        Files.createSymbolicLink(bootstrap, target)
        assertTrue(Files.isSymbolicLink(bootstrap))
        assertFalse(Files.exists(target.resolve("replay-fences"), NOFOLLOW_LINKS))

        // Characterizes the current validator, NOT a safe behavior: it checks
        // the terminal directory, not each ancestor of the requested path.
        assertFalse(FileGenerationReplayFence(root).isInstalled(
            MaintenanceOperationKind.RESTORE, generation,
        ))
        assertTrue(Files.isDirectory(target.resolve("replay-fences"), NOFOLLOW_LINKS))
        assertTrue(Files.isSymbolicLink(bootstrap))
        println("S1B1D2B0B2A_BOOTSTRAP_ANCESTOR_ALIAS_TRAVERSED_UNSAFE_DEV")
    }
}
