package com.svdatcore.datload.automatic

import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateReminderTest : FunSpec({
    class Scene(private val test: TestScope) {
        val updates = FakeUpdates().apply { published = "1.2.1" }
        var isEnabled = true
        var proposals = 0
        private var time = 100.days
        private val history = MemoryUpdateHistory()
        private var reminder = newReminder()

        init {
            test.backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
                updates.manager.proposals.collect { proposals++ }
            }
        }

        private fun newReminder() =
            UpdateReminder(updates.manager, { isEnabled }, history) { time.inWholeMilliseconds }

        suspend fun openApp(after: Duration = Duration.ZERO, isNewStart: Boolean = false) {
            time += after
            if (isNewStart) reminder = newReminder()
            reminder.proposeNewVersion()
            test.runCurrent()
        }
    }

    test("shows a new version when the app opens, and installs nothing by itself") {
        runTest {
            val scene = Scene(this)
            scene.openApp()
            scene.proposals shouldBe 1
            scene.updates.manager.newVersionData.value?.version.toString() shouldBe "1.2.1"
            scene.updates.prepared.shouldBeEmpty()
        }
    }

    test("does not insist: the same version comes back the next day") {
        runTest {
            val scene = Scene(this)
            scene.openApp()
            scene.openApp(after = 1.hours, isNewStart = true)
            scene.openApp(after = 7.hours)
            scene.proposals shouldBe 1

            scene.openApp(after = 17.hours)
            scene.proposals shouldBe 2
        }
    }

    test("a newer version is shown without waiting for the next day") {
        runTest {
            val scene = Scene(this)
            scene.openApp()
            scene.updates.published = "1.2.2"
            scene.openApp(after = 7.hours)
            scene.proposals shouldBe 2
        }
    }

    test("does not ask the server each time that the user comes back to the app") {
        runTest {
            val scene = Scene(this)
            repeat(10) { scene.openApp(after = 1.hours / 10) }
            scene.updates.checks shouldBe 1
        }
    }

    test("a clock that was moved back does not silence it") {
        runTest {
            val scene = Scene(this)
            scene.openApp()
            scene.openApp(after = -(30.days), isNewStart = true)
            scene.proposals shouldBe 2
        }
    }

    test("stays quiet without network, then checks again at the next opening") {
        runTest {
            val scene = Scene(this)
            scene.updates.networkFailure = IOException("no network")
            scene.openApp()
            scene.proposals shouldBe 0

            scene.updates.networkFailure = null
            scene.openApp()
            scene.proposals shouldBe 1
        }
    }

    test("does nothing when the user has turned it off") {
        runTest {
            val scene = Scene(this)
            scene.isEnabled = false
            scene.openApp()
            scene.updates.checks shouldBe 0
        }
    }

    test("the history survives a restart, and a damaged file is ignored") {
        val file = tempdir().resolve("update/history.json")
        FileUpdateHistory(file).last() shouldBe null

        val attempt = UpdateAttempt("1.2.1", 1, 123)
        FileUpdateHistory(file).save(attempt)
        FileUpdateHistory(file).last() shouldBe attempt

        file.writeText("{")
        FileUpdateHistory(file).last() shouldBe null
    }
})
