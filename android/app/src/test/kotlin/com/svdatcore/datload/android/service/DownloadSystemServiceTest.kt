package com.svdatcore.datload.android.service

import android.Manifest
import android.app.Application
import android.os.Looper
import com.svdatcore.core.downloader.db.IDownloadListDb
import com.svdatcore.core.downloader.downloaditem.DownloadStatus
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadItem
import com.svdatcore.datload.android.DatloadApp
import com.svdatcore.datload.android.util.DatloadAppManager
import com.svdatcore.datload.shared.util.DefinedPaths
import com.svdatcore.datload.shared.util.DownloadFoldersRegistry
import com.svdatcore.datload.shared.util.appinfo.PreviousVersion
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.context.stopKoin
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

@RunWith(RobolectricTestRunner::class)
@Config(application = DatloadApp::class, sdk = [36])
class DownloadSystemServiceTest : KoinComponent {
    private val application: Application get() = RuntimeEnvironment.getApplication()
    private val appManager: DatloadAppManager get() = get()
    private val exceptionHandler = Thread.getDefaultUncaughtExceptionHandler()

    @After
    fun stopTheApp() {
        get<CoroutineScope>().cancel()
        stopKoin()
        Thread.setDefaultUncaughtExceptionHandler(exceptionHandler)
    }

    /**
     * This is the real app, and its settings can only be opened once in a process: that is why there is a single test.
     */
    @Test
    fun `the service that the system starts again does its work, then stops`() {
        val withoutPermission = startLikeTheSystem()

        shadowOf(withoutPermission.get()).isStoppedBySelf shouldBe true
        appManager.isDownloadSystemBooted() shouldBe false
        withoutPermission.destroy()

        shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val update = File(get<DefinedPaths>().updateDownloadLocation.toFile(), "Datload_1.0.0.apk")
        val other = File(application.filesDir, "other.apk")
        addFinishedDownloads(update, other)
        pretendToBeUpgraded()

        startLikeTheSystem()

        waitUntil { appManager.isDownloadSystemBooted() }
        waitUntil { namesOfTheDownloads() == listOf(other.name) }
        update.exists() shouldBe false
        other.exists() shouldBe true
        waitUntil { shadowOf(application).nextStoppedService != null }
    }

    private fun startLikeTheSystem(): ServiceController<DownloadSystemService> {
        return Robolectric.buildService(DownloadSystemService::class.java).create().startCommand(0, 1)
    }

    private fun pretendToBeUpgraded() {
        get<DefinedPaths>().systemDir.resolve(".version").toFile().writeText("0.0.1")
        get<PreviousVersion>().boot()
    }

    private fun addFinishedDownloads(vararg files: File) = runBlocking {
        get<DownloadFoldersRegistry>().boot()
        files.forEachIndexed { index, file ->
            file.parentFile?.mkdirs()
            file.writeText("apk")
            get<IDownloadListDb>().add(finishedDownload(id = index + 1L, file))
        }
    }

    private fun namesOfTheDownloads() = runBlocking { get<IDownloadListDb>().getAll().map { it.name } }

    private fun finishedDownload(id: Long, file: File) = HttpDownloadItem(
        link = "https://example.com/${file.name}",
        id = id,
        folder = file.parent.orEmpty(),
        name = file.name,
        status = DownloadStatus.Completed,
    )

    private fun waitUntil(condition: () -> Boolean) = runBlocking {
        withTimeout(1.minutes) {
            while (!condition()) {
                shadowOf(Looper.getMainLooper()).idle()
                delay(20.milliseconds)
            }
        }
    }
}
