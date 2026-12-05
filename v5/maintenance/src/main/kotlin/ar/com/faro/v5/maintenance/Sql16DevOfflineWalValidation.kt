package ar.com.faro.v5.maintenance

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.SeekableByteChannel

/**
 * Bounded, read-only parser for an already copied SQLite WAL. Its checksums are
 * SQLite format checks, not signatures and not an authority to open the source.
 */
internal object Sql16DevOfflineWalValidation {
    const val MAX_WAL_BYTES = 16L * 1024L * 1024L
    private const val MAX_LOGICAL_BYTES = 128L * 1024L * 1024L
    private const val WAL_VERSION = 3007000
    private const val HEADER_BYTES = 32
    private const val FRAME_HEADER_BYTES = 24
    private val sqliteHeader = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

    /** No recovery/truncation: accept only a finite complete committed prefix without a tail. */
    fun requireCommittedSnapshot(main: SeekableByteChannel, wal: SeekableByteChannel) {
        check(wal.size() in (HEADER_BYTES + FRAME_HEADER_BYTES + 512L)..MAX_WAL_BYTES) {
            "G3B unacceptable material WAL length"
        }
        val dbHeader = readBytes(main, 100)
        check(dbHeader.copyOfRange(0, 16).contentEquals(sqliteHeader) &&
            dbHeader[18].toInt() == 2 && dbHeader[19].toInt() == 2) {
            "G3B material WAL requires a WAL-mode SQLite main header"
        }
        val encoded = ByteBuffer.wrap(dbHeader).getShort(16).toInt() and 0xffff
        val pageSize = if (encoded == 1) 65536 else encoded
        val headerBytes = readBytes(wal, HEADER_BYTES)
        val header = ByteBuffer.wrap(headerBytes)
        val checksumOrder = when (header.getInt(0)) {
            0x377f0682 -> ByteOrder.LITTLE_ENDIAN
            0x377f0683 -> ByteOrder.BIG_ENDIAN
            else -> error("G3B invalid WAL magic")
        }
        check(header.getInt(4) == WAL_VERSION && header.getInt(8) == pageSize &&
            pageSize in 512..65536 && (pageSize and (pageSize - 1)) == 0) {
            "G3B WAL header version/page size mismatch"
        }
        val frameSize = FRAME_HEADER_BYTES + pageSize
        val recordedSize = wal.size()
        check((recordedSize - HEADER_BYTES) % frameSize == 0L) { "G3B partial WAL frame" }
        val checksum = WalChecksum(checksumOrder)
        checksum.consume(headerBytes, 24)
        checksum.requireMatches(header.getInt(24), header.getInt(28))
        var lastFrameCommitted = false
        val maxPages = MAX_LOGICAL_BYTES / pageSize
        while (wal.position() < recordedSize) {
            val frameBytes = readBytes(wal, FRAME_HEADER_BYTES)
            val frame = ByteBuffer.wrap(frameBytes)
            val page = Integer.toUnsignedLong(frame.getInt(0))
            val committedPages = Integer.toUnsignedLong(frame.getInt(4))
            check(page in 1L..maxPages && committedPages in 0L..maxPages &&
                frame.getInt(8) == header.getInt(16) && frame.getInt(12) == header.getInt(20)) {
                "G3B invalid WAL frame bounds or stale salt"
            }
            checksum.consume(frameBytes, 8)
            checksum.consume(readBytes(wal, pageSize), pageSize)
            checksum.requireMatches(frame.getInt(16), frame.getInt(20))
            lastFrameCommitted = committedPages != 0L
        }
        check(lastFrameCommitted && wal.position() == recordedSize && wal.size() == recordedSize) {
            "G3B WAL must end at an intact committed frame"
        }
    }

    private fun readBytes(input: SeekableByteChannel, size: Int): ByteArray {
        val bytes = ByteArray(size)
        val buffer = ByteBuffer.wrap(bytes)
        while (buffer.hasRemaining()) {
            check(input.read(buffer) > 0) { "G3B truncated SQLite bytes" }
        }
        return bytes
    }

    private class WalChecksum(private val order: ByteOrder) {
        private var first = 0
        private var second = 0

        fun consume(bytes: ByteArray, length: Int) {
            check(length % 8 == 0)
            val words = ByteBuffer.wrap(bytes, 0, length).order(order)
            // SQLite uses uint32 modular addition. Kotlin Int overflow is the same bit pattern.
            while (words.hasRemaining()) {
                first += words.int + second
                second += words.int + first
            }
        }

        fun requireMatches(expectedFirst: Int, expectedSecond: Int) {
            check(first == expectedFirst && second == expectedSecond) { "G3B invalid WAL checksum" }
        }
    }
}
