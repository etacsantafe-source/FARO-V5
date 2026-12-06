package ar.com.faro.v5.app

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4W11CompanionDeliveryAndroidTest : S4W10IntegratedSyntheticReviewAndroidTest() {
    override val expectedApplicationId = "ar.com.faro.alpha.w11g15dev"

    override fun verifyDeliveredApk(app: Context) {
        val expected = checkNotNull(InstrumentationRegistry.getArguments().getString("faroExpectedDeliverySha256"))
        assertTrue(expected.matches(Regex("[0-9a-f]{64}")))
        val digest = MessageDigest.getInstance("SHA-256")
        File(app.applicationInfo.sourceDir).inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        assertEquals("instrumented APK must be the exact delivery binary", expected,
            digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) })
    }
}
