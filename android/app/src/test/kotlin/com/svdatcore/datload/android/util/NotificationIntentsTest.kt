package com.svdatcore.datload.android.util

import android.app.Application
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import androidx.core.content.ContextCompat
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class NotificationIntentsTest {
    private val context: Application get() = RuntimeEnvironment.getApplication()

    @Test
    fun `the button of a notification acts on its own download`() {
        val first = notificationActionIntent(context, AndroidConstants.Intents.STOP_ACTION, downloadId = 4)
        val second = notificationActionIntent(context, AndroidConstants.Intents.STOP_ACTION, downloadId = 5)

        first shouldNotBe second
        first.downloadId() shouldBe 4
        second.downloadId() shouldBe 5
    }

    @Test
    fun `a notification opens its own download`() {
        openDownloadIntent(context, downloadId = 4) shouldNotBe openDownloadIntent(context, downloadId = 5)
    }

    @Test
    fun `a button reaches a receiver that is closed to the other apps`() {
        val received = mutableListOf<String?>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                received += intent.action
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(AndroidConstants.Intents.STOP_ALL_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        val button = notificationActionIntent(context, AndroidConstants.Intents.STOP_ALL_ACTION)
        button.send()
        shadowOf(Looper.getMainLooper()).idle()

        shadowOf(button).savedIntent.`package` shouldBe context.packageName
        received.shouldContainExactly(AndroidConstants.Intents.STOP_ALL_ACTION)
    }

    private fun PendingIntent.downloadId(): Long {
        return shadowOf(this).savedIntent.getLongExtra(AndroidConstants.Intents.DOWNLOAD_ID, -1)
    }
}
