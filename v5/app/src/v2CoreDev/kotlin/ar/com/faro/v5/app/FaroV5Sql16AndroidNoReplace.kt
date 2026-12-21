package ar.com.faro.v5.app

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Process
import android.system.OsConstants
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
