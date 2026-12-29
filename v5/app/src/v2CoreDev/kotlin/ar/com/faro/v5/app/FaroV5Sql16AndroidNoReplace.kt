package ar.com.faro.v5.app

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Process
import android.system.Os
import android.system.OsConstants
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import ar.com.faro.v5.maintenance.BetaGenesisInstallRequest
import ar.com.faro.v5.maintenance.Sql16DevNoReplacePublisher
import ar.com.faro.v5.maintenance.Sql16DevNoReplaceResult
import java.io.IOException

/** Android transport only; the protected SQL16 bootstrap owner retains pointer authority. */
internal object FaroV5Sql16AndroidNoReplace {
    fun forIsolatedDevApp(context: Context): Sql16DevNoReplacePublisher =
        isolatedPublisher(context) { FaroV5V2CoreDevPackagePolicy.acceptsSyntheticEnrollment(it) }

    fun forProductObjectiveDev(context: Context): Sql16DevNoReplacePublisher =
        isolatedPublisher(context) { it == "ar.com.faro.alpha.productfirstdev" }

    fun forProductFinanceDev(context: Context): Sql16DevNoReplacePublisher =
        isolatedPublisher(context) { it == "ar.com.faro.alpha.productfirstdev" }

    fun forProductKitchenDev(context: Context): Sql16DevNoReplacePublisher =
        isolatedPublisher(context) { it == "ar.com.faro.alpha.productfirstdev" }

    /** Narrow beta seq1 transport only. The original Android installation identity
     * is independently re-opened before every use. No root lease or owner grant. */
    fun forBetaGenesisDev(context: Context, expected: BetaGenesisInstallRequest): Sql16DevNoReplacePublisher =
        forGenesisBound(context, expected, false)

    fun forAlphaFinanceGenesis(context: Context, expected: BetaGenesisInstallRequest): Sql16DevNoReplacePublisher =
        forGenesisBound(context, expected, true)

    private fun forGenesisBound(context: Context, expected: BetaGenesisInstallRequest, alpha: Boolean): Sql16DevNoReplacePublisher {
        val app = context.applicationContext
        if (alpha) FaroV5BetaAndroidGenesisIdentity.verifyExistingAlphaFinance(app, expected)
        else FaroV5BetaAndroidGenesisIdentity.verifyExistingDev(app, expected)
        fun verify(directory: java.nio.file.Path) =
            if (alpha) FaroV5BetaAndroidGenesisIdentity.verifyAlphaFinanceTransportRoot(app, expected, directory)
            else FaroV5BetaAndroidGenesisIdentity.verifyTransportRoot(app, expected, directory)
        System.loadLibrary("faro_sql16_android_noreplace")
        return Sql16DevNoReplacePublisher { directory, dir, temporary, source, target ->
            val identity = verify(directory)
            check(temporary == ".beta-first-pointer-v1.tmp" && target == "active-00000000000000000001.bin")
            when (publishBetaNative(directory.toString(), dir.device, dir.inode, temporary,
                source.device, source.inode, target, identity.uid)) {
                0 -> {
                    val after = verify(directory)
                    val d = Os.lstat(directory.toString())
                    val f = Os.lstat(directory.resolve(target).toString())
                    check(after.identitySha256 == identity.identitySha256 && d.st_dev == dir.device && d.st_ino == dir.inode &&
                        f.st_dev == source.device && f.st_ino == source.inode && f.st_nlink == 1L &&
                        OsConstants.S_ISREG(f.st_mode) && Files.notExists(directory.resolve(temporary), NOFOLLOW_LINKS))
                    Sql16DevNoReplaceResult.PUBLISHED_AND_SYNCED
                }
                OsConstants.EEXIST -> Sql16DevNoReplaceResult.EXISTS
                else -> throw IOException("Native isolated beta pointer publication unverified")
            }
        }
    }

    private external fun publishBetaNative(
        directory: String, directoryDevice: Long, directoryInode: Long,
        source: String, sourceDevice: Long, sourceInode: Long, destination: String, uid: Int,
    ): Int

    private fun isolatedPublisher(context: Context, acceptsPackage: (String) -> Boolean): Sql16DevNoReplacePublisher {
        val app = context.applicationContext
        fun requireIsolated() {
            check(acceptsPackage(app.packageName) &&
                (app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0 &&
                app.applicationInfo.uid == Process.myUid() &&
                !FaroV5HostCertification.V2_ACTIVE_ENABLED) { "Android SQL16 publisher is isolated DEV only" }
        }
        requireIsolated()
        System.loadLibrary("faro_sql16_android_noreplace")
        return Sql16DevNoReplacePublisher { directory, dir, temporary, source, target ->
            requireIsolated()
            check(directory.isAbsolute && directory.normalize() == directory &&
                directory.fileName.toString() == "active" && directory.parent.fileName.toString() == "bootstrap")
            when (publishNative(directory.toString(), dir.device, dir.inode, temporary, source.device, source.inode, target)) {
                0 -> Sql16DevNoReplaceResult.PUBLISHED_AND_SYNCED
                OsConstants.EEXIST -> Sql16DevNoReplaceResult.EXISTS
                else -> throw IOException("Native isolated SQL16 publication could not be verified")
            }
        }
    }

    private external fun publishNative(
        directory: String, directoryDevice: Long, directoryInode: Long,
        source: String, sourceDevice: Long, sourceInode: Long, destination: String,
    ): Int
}
