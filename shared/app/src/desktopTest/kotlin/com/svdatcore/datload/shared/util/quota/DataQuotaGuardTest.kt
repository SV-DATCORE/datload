package com.svdatcore.datload.shared.util.quota

import com.svdatcore.core.downloader.DownloadManagerEvents
import com.svdatcore.core.downloader.downloaditem.EmptyContext
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadItem
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val HOUR = 3_600_000L
private const val START = 1_000_000L

private class FakeDownloads : QuotaDownloads {
    override val events = MutableSharedFlow<DownloadManagerEvents>(extraBufferCapacity = 10)
    var sizes = mapOf(1L to 0L, 2L to 0L)
    var active = HeldDownloads()
    val resumed = mutableListOf<HeldDownloads>()

    override fun sizes() = sizes
    override suspend fun stopActive() = active.also { active = HeldDownloads() }
    override suspend fun resume(held: HeldDownloads) {
        resumed += held
        active += held
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class DataQuotaGuardTest : FunSpec({
    class Case(val scope: TestScope, val quota: MutableStateFlow<DataQuota>) {
        val downloads = FakeDownloads()
        val messages = mutableListOf<DataQuota>()
        val guard = DataQuotaGuard(quota, downloads, scope.backgroundScope) { START + scope.currentTime }

        fun start() {
            scope.backgroundScope.launch { guard.stopped.toList(messages) }
            guard.boot()
            scope.runCurrent()
        }

        fun pass(millis: Long) {
            scope.advanceTimeBy(millis)
            scope.runCurrent()
        }
    }

    fun case(
        quota: DataQuota = DataQuota(isEnabled = true, maxBytes = 1000, periodHours = 2),
        block: Case.() -> Unit,
    ) = runTest { Case(this, MutableStateFlow(quota)).block() }

    test("the downloads stop at the limit and continue with the next period") {
        case {
            downloads.active = HeldDownloads(ids = setOf(1), queueIds = setOf(9))
            start()
            downloads.sizes = mapOf(1L to 600L, 2L to 0L)
            pass(1000)
            messages.shouldBeEmpty()
            downloads.sizes = mapOf(1L to 600L, 2L to 400L)
            pass(1000)
            messages.size shouldBe 1
            quota.value.held shouldBe HeldDownloads(setOf(1), setOf(9))
            downloads.resumed.shouldBeEmpty()

            pass(2 * HOUR)
            downloads.resumed shouldBe listOf(HeldDownloads(setOf(1), setOf(9)))
            quota.value.held.isEmpty shouldBe true
        }
    }

    test("a download started in the meantime waits too") {
        case {
            start()
            downloads.sizes = mapOf(1L to 1000L)
            pass(1000)
            downloads.active = HeldDownloads(ids = setOf(2))
            pass(1000)
            downloads.active.isEmpty shouldBe true
            quota.value.held.ids shouldBe setOf(2L)
            messages.size shouldBe 1
        }
    }

    test("the downloads continue at once when the quota is removed or increased") {
        listOf<DataQuota.() -> DataQuota>({ copy(isEnabled = false) }, { copy(maxBytes = 5000) }).forEach { change ->
            case {
                downloads.active = HeldDownloads(ids = setOf(1))
                start()
                downloads.sizes = mapOf(1L to 1000L)
                pass(1000)
                quota.value = quota.value.change()
                pass(1000)
                downloads.resumed shouldBe listOf(HeldDownloads(setOf(1)))
            }
        }
    }

    test("the downloads stopped before the app was closed continue after the period") {
        case(
            DataQuota(
                isEnabled = true, maxBytes = 1000, periodHours = 2,
                periodStart = START - HOUR, receivedBytes = 1000, held = HeldDownloads(setOf(1)),
            )
        ) {
            start()
            pass(HOUR / 2)
            downloads.resumed.shouldBeEmpty()
            pass(HOUR)
            downloads.resumed.size shouldBe 1
        }
    }

    test("a file which is complete between two checks is counted") {
        case {
            start()
            val item = HttpDownloadItem(link = "https://a.example/b", id = 5, folder = "f", name = "b", contentLength = 1200)
            downloads.events.tryEmit(DownloadManagerEvents.OnJobAdded(item, EmptyContext))
            downloads.events.tryEmit(DownloadManagerEvents.OnJobCompleted(item, EmptyContext))
            pass(1000)
            quota.value.receivedBytes shouldBe 1200
        }
    }

    test("what is dropped then received again is counted once more, not the whole file") {
        case {
            start()
            downloads.sizes = mapOf(1L to 500L)
            pass(1000)
            // a pause drops the unfinished segments
            downloads.sizes = mapOf(1L to 490L)
            pass(2000)
            quota.value.receivedBytes shouldBe 500
            downloads.sizes = mapOf(1L to 520L)
            pass(2000)
            quota.value.receivedBytes shouldBe 530
            messages.shouldBeEmpty()
        }
    }

    test("a download which is started again from its beginning is counted again") {
        case {
            start()
            downloads.sizes = mapOf(1L to 300L)
            pass(1000)
            downloads.sizes = mapOf(1L to 0L)
            pass(1000)
            downloads.sizes = mapOf(1L to 300L)
            pass(2000)
            quota.value.receivedBytes shouldBe 600
        }
    }

    test("a converted file counts for what was received, whatever its final size") {
        listOf(100L, 900L).forEach { finalSize ->
            case {
                start()
                downloads.sizes = mapOf(1L to 400L)
                pass(1000)
                val item = HttpDownloadItem(link = "https://a.example/b", id = 1, folder = "f", name = "b", contentLength = finalSize)
                downloads.events.tryEmit(DownloadManagerEvents.OnJobCompleted(item, EmptyContext, receivedSize = 410))
                downloads.sizes = emptyMap()
                pass(2000)
                quota.value.receivedBytes shouldBe 410
            }
        }
    }

    test("what is received while the quota is off is not counted") {
        case {
            downloads.active = HeldDownloads(ids = setOf(1))
            start()
            downloads.sizes = mapOf(1L to 100L)
            pass(1000)
            quota.value = quota.value.copy(isEnabled = false)
            pass(1000)
            downloads.sizes = mapOf(1L to 6000L)
            pass(1000)
            quota.value = quota.value.copy(isEnabled = true)
            pass(3000)
            messages.shouldBeEmpty()
            downloads.sizes = mapOf(1L to 6050L)
            pass(3000)
            quota.value.receivedBytes shouldBe 150
        }
    }

    test("the usage is saved from time to time, and at the end of the downloads") {
        case {
            start()
            downloads.sizes = mapOf(1L to 10L)
            pass(1000)
            quota.value.receivedBytes shouldBe 0
            pass(1000)
            quota.value.receivedBytes shouldBe 10
            repeat(11) {
                downloads.sizes = mapOf(1L to 11L + it)
                pass(1000)
            }
            (quota.value.receivedBytes > 10) shouldBe true
        }
    }
})
