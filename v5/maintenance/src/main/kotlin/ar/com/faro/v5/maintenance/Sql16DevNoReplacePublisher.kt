package ar.com.faro.v5.maintenance

import java.nio.file.Path

data class Sql16DevUnixIdentity(val device: Long, val inode: Long)

enum class Sql16DevNoReplaceResult { PUBLISHED_AND_SYNCED, EXISTS }

/** Trusted isolated-device primitive. Not a lease, pointer grant, or app activation. */
fun interface Sql16DevNoReplacePublisher {
    fun publish(
        directory: Path, expectedDirectory: Sql16DevUnixIdentity,
        sourceLeaf: String, expectedSource: Sql16DevUnixIdentity, finalLeaf: String,
    ): Sql16DevNoReplaceResult
}
