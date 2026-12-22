package com.svdatcore.datload.android

import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.pm.ActivityInfo
import com.svdatcore.datload.android.pages.add.AddDownloadActivity
import com.svdatcore.datload.android.pages.browser.BrowserActivity
import com.svdatcore.datload.android.pages.crashreport.CrashReportActivity
import com.svdatcore.datload.android.pages.downloaderror.DownloadErrorActivity
import com.svdatcore.datload.android.pages.singledownload.SingleDownloadPageActivity
import com.svdatcore.datload.android.ui.MainActivity
import com.svdatcore.datload.android.util.AndroidDefinedPaths
import com.svdatcore.datload.shared.util.SharedConstants
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import okio.Path.Companion.toPath
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser
import kotlin.reflect.KClass

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class ManifestTest {
    private val context: Application get() = RuntimeEnvironment.getApplication()

    @Test
    fun `the screens that only Datload opens are closed to the other apps`() {
        listOf(SingleDownloadPageActivity::class, DownloadErrorActivity::class, CrashReportActivity::class)
            .filter { infoOf(it).exported }
            .shouldBeEmpty()
    }

    @Test
    fun `the screens that the other apps open stay open`() {
        listOf(MainActivity::class, BrowserActivity::class, AddDownloadActivity::class)
            .filterNot { infoOf(it).exported }
            .shouldBeEmpty()
    }

    @Test
    fun `the browser keeps its tabs when the phone is turned or changes its theme`() {
        val handledByTheBrowser = infoOf(BrowserActivity::class).configChanges
        val changes = mapOf(
            "orientation" to ActivityInfo.CONFIG_ORIENTATION,
            "screenSize" to ActivityInfo.CONFIG_SCREEN_SIZE,
            "screenLayout" to ActivityInfo.CONFIG_SCREEN_LAYOUT,
            "smallestScreenSize" to ActivityInfo.CONFIG_SMALLEST_SCREEN_SIZE,
            "keyboardHidden" to ActivityInfo.CONFIG_KEYBOARD_HIDDEN,
            "uiMode" to ActivityInfo.CONFIG_UI_MODE,
        )

        changes.filterValues { handledByTheBrowser and it == 0 }.keys shouldBe emptySet()
    }

    @Test
    fun `the passwords and cookies are never copied to another phone`() {
        val paths = AndroidDefinedPaths(dataDir = SharedConstants.dataDirName.toPath())
        val secrets = listOf(paths.proxySettingsFile, paths.perHostSettingsFile, paths.downloadDbDir, paths.systemDir)
            .map { "file" to it.toString().replace('\\', '/') }
            .plus("root" to "app_webview")

        excludedFrom(R.xml.backup_rules) shouldBe mapOf("full-backup-content" to secrets)
        excludedFrom(R.xml.data_extraction_rules) shouldBe mapOf("cloud-backup" to secrets, "device-transfer" to secrets)
    }

    /** The domain and the path of what is left out, for each kind of copy. */
    private fun excludedFrom(rules: Int): Map<String, List<Pair<String, String>>> {
        val excluded = mutableMapOf<String, List<Pair<String, String>>>()
        val parents = ArrayDeque<String>()
        context.resources.getXml(rules).use { xml ->
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                when (xml.eventType) {
                    XmlPullParser.START_TAG -> {
                        if (xml.name == "exclude") {
                            val path = xml.getAttributeValue(null, "domain") to xml.getAttributeValue(null, "path")
                            excluded.merge(parents.last(), listOf(path)) { old, new -> old + new }
                        }
                        parents.addLast(xml.name)
                    }

                    XmlPullParser.END_TAG -> parents.removeLast()
                }
            }
        }
        return excluded
    }

    private fun infoOf(activity: KClass<out Activity>): ActivityInfo {
        return context.packageManager.getActivityInfo(ComponentName(context, activity.java), 0)
    }
}
