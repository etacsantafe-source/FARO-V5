package ar.com.faro.v5.maintenance

import java.nio.channels.FileChannel
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.WRITE
import java.util.concurrent.TimeUnit
import javax.tools.ToolProvider
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/**
 * S1B1C: physical Linux/JDK21 filesystem behavior characterization only.
 * No source-main CAS implementation and no security certification for SQL16.
 * All filesystem writes are bounded to @TempDir; child JVMs have no FARO host data.
 */
class Sql16RootCasFilesystemProbeT2Test {
    @TempDir lateinit var root: Path

    /** Compile a tiny, independent Java helper within the disposable test root. */
    private fun compileChild(): Unit {
        val javaFile = root.resolve("IsolatedRootFsProbe.java")
        Files.writeString(
            javaFile,
            """
            import java.nio.channels.FileChannel;
            import java.nio.channels.FileLock;
            import java.nio.charset.StandardCharsets;
            import java.nio.file.FileAlreadyExistsException;
            import java.nio.file.Files;
            import java.nio.file.Path;
            import java.nio.file.StandardOpenOption;
            import java.util.concurrent.TimeUnit;
            public final class IsolatedRootFsProbe {
                public static void main(String[] args) throws Exception {
                    if ("lock".equals(args[0])) {
                        try (FileChannel ch = FileChannel.open(
                                Path.of(args[1]),
                                StandardOpenOption.CREATE, StandardOpenOption.WRITE)) {
                            try (FileLock held = ch.tryLock()) {
                                System.out.println(held == null ? "BUSY" : "ACQUIRED");
                            }
                        }
                        return;
                    }
                    if ("create".equals(args[0])) {
                        Path target = Path.of(args[1]);
                        Path barrier = Path.of(args[2]);
                        Files.createFile(Path.of(args[3]));
                        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(12);
                        while (!Files.exists(barrier)) {
                            if (System.nanoTime() > deadline) {
                                throw new IllegalStateException("barrier timeout");
                            }
                            Thread.sleep(10);
                        }
                        try {
                            Files.write(
                                target,
                                args[4].getBytes(StandardCharsets.UTF_8),
                                StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                            System.out.println("CREATED");
                        } catch (FileAlreadyExistsException expected) {
                            System.out.println("EXISTS");
                        }
                        return;
                    }
                    throw new IllegalArgumentException("unsupported isolated probe mode");
                }
            }
            """.trimIndent(),
        )
        val compiler = checkNotNull(ToolProvider.getSystemJavaCompiler()) {
            "S1B1C requires the genuine JDK21 compiler, not a JRE or a mock"
        }
        assertEquals(
            0,
            compiler.run(null, null, null, "-d", root.toString(), javaFile.toString()),
            "isolated Java subprocess fixture must compile",
        )
    }

    private fun child(vararg args: String): Process {
        val java = Path.of(System.getProperty("java.home"), "bin", "java").toString()
        return ProcessBuilder(
            listOf(java, "-cp", root.toString(), "IsolatedRootFsProbe") + args.toList(),
        ).directory(root.toFile()).redirectErrorStream(true).start()
    }

    private fun outputOf(process: Process): String {
        try {
            assertTrue(process.waitFor(20, TimeUnit.SECONDS), "subprocess exceeded hard timeout")
            val output = process.inputStream.bufferedReader().use { it.readText().trim() }
            assertEquals(0, process.exitValue(), "isolated subprocess output: " + output)
            return output
        } finally {
            if (process.isAlive) {
                process.destroyForcibly()
                process.waitFor(5, TimeUnit.SECONDS)
            }
        }
    }

    private fun stop(process: Process) {
        if (process.isAlive) {
            process.destroyForcibly()
            process.waitFor(5, TimeUnit.SECONDS)
        }
    }

    @Test
    fun s1b1cRootFileLockExcludesCooperativeDifferentJdkProcess() {
        compileChild()
        val path = root.resolve("finance9-dev-root.lock")
        FileChannel.open(path, CREATE, WRITE).use { channel ->
            channel.lock().use { lease ->
                assertTrue(lease.isValid)
                assertEquals("BUSY", outputOf(child("lock", path.toString())))
                assertTrue(lease.isValid)
            }
        }
        assertEquals("ACQUIRED", outputOf(child("lock", path.toString())))
    }

    @Test
    fun s1b1cCreateNewHasExactlyOneWinnerAcrossTwoRealProcesses() {
        compileChild()
        val target = root.resolve("single-winner.bin")
        val barrier = root.resolve("start-gate")
        val readyA = root.resolve("ready-a")
        val readyB = root.resolve("ready-b")
        val a = child("create", target.toString(), barrier.toString(), readyA.toString(), "writer-a")
        val b = child("create", target.toString(), barrier.toString(), readyB.toString(), "writer-b")
        try {
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15)
            while (!(Files.exists(readyA) && Files.exists(readyB)) &&
                System.nanoTime() < deadline && a.isAlive && b.isAlive
            ) {
                Thread.sleep(20)
            }
            assertTrue(Files.exists(readyA) && Files.exists(readyB), "both processes must reach barrier")
            Files.createFile(barrier)
            assertEquals(setOf("CREATED", "EXISTS"), setOf(outputOf(a), outputOf(b)))
            val bytes = Files.readString(target)
            assertTrue(bytes == "writer-a" || bytes == "writer-b")
        } finally {
            stop(a)
            stop(b)
        }
    }

    @Test
    fun s1b1cAtomicMoveExistingDestinationIsOnlyAProviderObservation() {
        val source = root.resolve("temporary")
        val target = root.resolve("existing")
        Files.writeString(source, "NEW", CREATE_NEW, WRITE)
        Files.writeString(target, "OLD", CREATE_NEW, WRITE)
        val result = runCatching { Files.move(source, target, ATOMIC_MOVE) }
        if (result.isSuccess) {
            assertFalse(Files.exists(source))
            assertEquals("NEW", Files.readString(target))
            println("S1B1C_ATOMIC_MOVE_PROVIDER_OBSERVATION_REPLACED_NOT_NO_REPLACE_CERTIFIED")
        } else {
            val failure = result.exceptionOrNull()
            assertTrue(
                failure is FileAlreadyExistsException || failure is AtomicMoveNotSupportedException,
                "unknown ATOMIC_MOVE failure on physical provider: " + failure,
            )
            assertEquals("OLD", Files.readString(target))
            assertEquals("NEW", Files.readString(source))
            println("S1B1C_ATOMIC_MOVE_PROVIDER_OBSERVATION_REJECTED_OR_UNSUPPORTED")
        }
    }

    @Test
    fun s1b1cIncompleteDurableRecordFailsClosedWithoutRecoveryOrPublication() {
        val pointer = FileActiveGenerationPointer(root)
        val active = root.resolve("bootstrap").resolve("active")
        val bad = active.resolve("active-00000000000000000001.bin")
        val invalid = byteArrayOf(1, 2, 3)
        Files.write(bad, invalid, CREATE_NEW, WRITE)
        assertThrows(Exception::class.java) { pointer.read() }
        assertTrue(Files.readAllBytes(bad).contentEquals(invalid))
        Files.list(active).use { assertEquals(1L, it.count()) }
    }

    @Test
    fun s1b1cRootSymlinkAliasResolvesToSameCanonicalDirectory() {
        val canonical = Files.createDirectory(root.resolve("canonical"))
        val alias = root.resolve("alias")
        Files.createSymbolicLink(alias, canonical)
        assertTrue(Files.isSymbolicLink(alias))
        assertTrue(alias.toAbsolutePath().normalize() != canonical.toAbsolutePath().normalize())
        assertEquals(canonical.toRealPath(), alias.toRealPath())
        println("S1B1C_CANONICAL_PATH_OBSERVED_NOT_OWNER_PROOF")
    }
}
