package ar.com.faro.v5.maintenance

import java.io.IOException
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.NoSuchFileException
import java.nio.file.OpenOption
import java.nio.file.Path
import java.nio.file.SecureDirectoryStream
import java.nio.file.StandardOpenOption.READ
import java.nio.file.attribute.BasicFileAttributes
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/**
 * D2B0B2B1: four synthetic JDK21/Linux descriptor-anchored characterizations.
 * This test neither invokes FARO runtime paths nor authorizes SQL16 PRE/CAS.
 * The provider MUST support SecureDirectoryStream: no skip/fallback to Path.
 */
class Sql16SecureDirectoryStreamAnchoringT2Test {
    @TempDir lateinit var root: Path

    private data class Entry(
        val relative: String,
        val directory: Boolean,
        val symbolicLink: Boolean,
        val size: Long,
        val fileKey: String,
    )

    private fun snapshot(): List<Entry> = Files.walk(root).use { paths ->
        paths.map { p ->
            val a = Files.readAttributes(
                p, BasicFileAttributes::class.java, NOFOLLOW_LINKS,
            )
            Entry(
                root.relativize(p).toString(), a.isDirectory, a.isSymbolicLink,
                a.size(), checkNotNull(a.fileKey()).toString(),
            )
        }.toList().sortedBy { it.relative }
    }

    private fun <T> withSecure(
        directory: Path,
        block: (SecureDirectoryStream<Path>) -> T,
    ): T = Files.newDirectoryStream(directory).use { initial ->
        assertTrue(initial is SecureDirectoryStream<*>) {
            "D2B0B2B1 requires a descriptor-anchored provider: fail closed"
        }
        @Suppress("UNCHECKED_CAST")
        block(initial as SecureDirectoryStream<Path>)
    }

    private fun readMarker(base: SecureDirectoryStream<Path>): String =
        base.newDirectoryStream(Path.of("bootstrap"), NOFOLLOW_LINKS).use { bootstrap ->
            bootstrap.newDirectoryStream(Path.of("replay-fences"), NOFOLLOW_LINKS).use { replay ->
                val readOnly: Set<OpenOption> = setOf(READ, NOFOLLOW_LINKS)
                replay.newByteChannel(Path.of("marker.txt"), readOnly).use { channel ->
                    val buffer = ByteBuffer.allocate(256)
                    val length = channel.read(buffer)
                    check(length > 0) { "marker missing/empty" }
                    String(buffer.array(), 0, length, Charsets.UTF_8)
                }
            }
        }

    @Test
    fun s1b1d2b0b2b1ExistingTreeNoCreate() {
        val replay = Files.createDirectories(root.resolve("bootstrap/replay-fences"))
        Files.writeString(replay.resolve("marker.txt"), "canonical")
        val before = snapshot()

        withSecure(root) { opened ->
            assertEquals("canonical", readMarker(opened))
        }

        assertEquals(before, snapshot())
        println("S1B1D2B0B2B1_EXISTING_TREE_NO_NEW_ENTRIES_LINUX_JDK21")
    }

    @Test
    fun s1b1d2b0b2b1MissingChildFailsClosed() {
        Files.createDirectory(root.resolve("bootstrap"))
        val replay = root.resolve("bootstrap/replay-fences")
        val before = snapshot()

        withSecure(root) { opened ->
            opened.newDirectoryStream(Path.of("bootstrap"), NOFOLLOW_LINKS).use { bootstrap ->
                assertThrows(NoSuchFileException::class.java) {
                    bootstrap.newDirectoryStream(Path.of("replay-fences"), NOFOLLOW_LINKS).close()
                }
            }
        }

        assertFalse(Files.exists(replay, NOFOLLOW_LINKS))
        assertEquals(before, snapshot())
        println("S1B1D2B0B2B1_MISSING_CHILD_FAILS_CLOSED_NO_MKDIR")
    }

    @Test
    fun s1b1d2b0b2b1SymlinkAncestorRejectedWithoutTargetMutation() {
        val target = Files.createDirectory(root.resolve("alias-target"))
        Files.createSymbolicLink(root.resolve("bootstrap"), target)
        val before = snapshot()

        withSecure(root) { opened ->
            assertThrows(IOException::class.java) {
                opened.newDirectoryStream(Path.of("bootstrap"), NOFOLLOW_LINKS).close()
            }
        }

        assertFalse(Files.exists(target.resolve("replay-fences"), NOFOLLOW_LINKS))
        assertEquals(before, snapshot())
        println("S1B1D2B0B2B1_SYMLINK_ANCESTOR_REJECTED_NO_TARGET_MUTATION")
    }

    @Test
    fun s1b1d2b0b2b1DescriptorRemainsAnchoredAfterRootRename() {
        val trusted = Files.createDirectory(root.resolve("trusted"))
        val original = Files.createDirectories(trusted.resolve("bootstrap/replay-fences"))
        Files.writeString(original.resolve("marker.txt"), "original")

        val replacement = Files.createDirectory(root.resolve("replacement"))
        val attacker = Files.createDirectories(replacement.resolve("bootstrap/replay-fences"))
        Files.writeString(attacker.resolve("marker.txt"), "replacement")

        withSecure(trusted) { opened ->
            Files.move(trusted, root.resolve("trusted-moved"))
            Files.move(replacement, trusted)

            // An open Linux directory descriptor continues pointing to the
            // original directory, never to the replacement of its pathname.
            // A future real owner MUST separately detect revocation/rename.
            assertEquals("original", readMarker(opened))
            assertEquals("replacement", Files.readString(
                trusted.resolve("bootstrap/replay-fences/marker.txt"),
            ))
        }
        println("S1B1D2B0B2B1_DESCRIPTOR_ANCHORED_AFTER_ROOT_PATH_REPLACEMENT")
    }
}
