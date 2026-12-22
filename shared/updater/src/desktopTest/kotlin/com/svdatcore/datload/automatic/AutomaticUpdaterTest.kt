package com.svdatcore.datload.automatic

import com.svdatcore.datload.UpdateCheckStatus
import com.svdatcore.datload.updateapplier.AfterUpdate
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import java.io.IOException
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class AutomaticUpdaterTest : FunSpec({
    class Scene(private val test: TestScope, val history: UpdateHistory = MemoryUpdateHistory()) {
        val updates = FakeUpdates()
        val isEnabled = MutableStateFlow(true)
        var isAppFree = true
        var proposals = 0
        val updater = AutomaticUpdater(updates.manager, isEnabled, history, now = { 0L }) { isAppFree }

        fun start() = apply {
            test.backgroundScope.launch { updates.manager.proposals.collect { proposals++ } }
            test.backgroundScope.launch { updater.run() }
        }
    }

    // the check, then the three moments when the app must be free
    val enoughToInstall = AutomaticUpdater.START_DELAY + 2.minutes

    test("installs a new version in the background when nobody needs the app, without a word") {
        runTest {
            val scene = Scene(this).start()
            scene.updates.published = "1.2.1"

            advanceTimeBy(enoughToInstall)

            scene.updates.installed shouldContainExactly listOf("1.2.1" to AfterUpdate.StayInBackground)
            scene.updates.manager.updateCheckStatus.value shouldBe UpdateCheckStatus.IDLE
            scene.proposals shouldBe 0
        }
    }

    test("downloads the new version but waits as long as the app is used") {
        runTest {
            val scene = Scene(this).start()
            scene.updates.published = "1.2.1"
            scene.isAppFree = false

            advanceTimeBy(3.days)
            scene.updates.prepared shouldContainExactly listOf("1.2.1")
            scene.updates.installed.shouldBeEmpty()

            scene.isAppFree = true
            advanceTimeBy(2.minutes)
            scene.updates.installed shouldContainExactly listOf("1.2.1" to AfterUpdate.StayInBackground)
        }
    }

    test("does not take the moment between two windows for a free app") {
        runTest {
            val scene = Scene(this).start()
            scene.updates.published = "1.2.1"
            scene.isAppFree = false
            advanceTimeBy(enoughToInstall)

            repeat(20) {
                scene.isAppFree = true
                advanceTimeBy(AutomaticUpdater.QUIET_CHECK_INTERVAL)
                scene.isAppFree = false
                advanceTimeBy(AutomaticUpdater.QUIET_CHECK_INTERVAL)
            }

            scene.updates.installed.shouldBeEmpty()
        }
    }

    test("installs the ready version when the user quits, and leaves the app closed") {
        runTest {
            val scene = Scene(this).start()
            scene.updates.published = "1.2.1"
            scene.isAppFree = false
            advanceTimeBy(enoughToInstall)

            scene.updater.installOnQuit()

            scene.updates.installed shouldContainExactly listOf("1.2.1" to AfterUpdate.StayClosed)
        }
    }

    test("quitting is never prevented") {
        runTest {
            val scene = Scene(this).start()
            scene.updater.installOnQuit() // nothing is ready
            scene.updates.published = "1.2.1"
            scene.updates.installationFailure = IOException("the disk is full")
            scene.isAppFree = false
            advanceTimeBy(enoughToInstall)

            scene.updater.installOnQuit()

            scene.updates.installed.shouldBeEmpty()
        }
    }

    test("gives up when the user comes back while the files are extracted, and tries again later") {
        runTest {
            val scene = Scene(this).start()
            scene.updates.published = "1.2.1"
            scene.updates.installationTime = 40.seconds
            // the third quiet moment, then half of the extraction
            advanceTimeBy(AutomaticUpdater.START_DELAY + AutomaticUpdater.QUIET_CHECK_INTERVAL * 3 + 20.seconds)
            scene.isAppFree = false
            advanceTimeBy(2.hours)
            scene.updates.installed.shouldBeEmpty()
            // it is not a failure of this version
            scene.history.attemptsFor("1.2.1") shouldBe 0

            scene.isAppFree = true
            advanceTimeBy(2.minutes)
            scene.updates.installed shouldContainExactly listOf("1.2.1" to AfterUpdate.StayInBackground)
        }
    }

    test("quitting during an installation in the background doesn't open the app again") {
        runTest {
            val scene = Scene(this).start()
            scene.updates.published = "1.2.1"
            scene.updates.installationTime = 10.seconds
            advanceTimeBy(AutomaticUpdater.START_DELAY + AutomaticUpdater.QUIET_CHECK_INTERVAL * 3 + 5.seconds)

            scene.updater.installOnQuit()

            scene.updates.installed shouldContainExactly listOf("1.2.1" to AfterUpdate.StayClosed)
        }
    }

    test("a second request to quit waits for the installation instead of cutting it") {
        runTest {
            val scene = Scene(this).start()
            scene.updates.published = "1.2.1"
            scene.updates.installationTime = 10.seconds
            scene.isAppFree = false
            advanceTimeBy(enoughToInstall)

            backgroundScope.launch { scene.updater.installOnQuit() }
            advanceTimeBy(5.seconds)
            scene.updater.installOnQuit()

            scene.updates.installed shouldContainExactly listOf("1.2.1" to AfterUpdate.StayClosed)
        }
    }

    test("a download that the user has paused doesn't end the automatic updates") {
        runTest {
            val scene = Scene(this).start()
            scene.updates.published = "1.2.1"
            scene.updates.preparationFailure = CancellationException("paused")
            advanceTimeBy(enoughToInstall)

            scene.updates.preparationFailure = null
            advanceTimeBy(AutomaticUpdater.RETRY_INTERVAL + 2.minutes)

            scene.updates.installed shouldContainExactly listOf("1.2.1" to AfterUpdate.StayInBackground)
        }
    }

    test("a newer version replaces the one that was waiting") {
        runTest {
            val scene = Scene(this).start()
            scene.updates.published = "1.2.1"
            scene.isAppFree = false
            advanceTimeBy(enoughToInstall)
            scene.updates.published = "1.2.2"
            advanceTimeBy(AutomaticUpdater.CHECK_INTERVAL)

            scene.updater.installOnQuit()

            scene.updates.installed shouldContainExactly listOf("1.2.2" to AfterUpdate.StayClosed)
        }
    }

    test("a version that was withdrawn is not installed") {
        runTest {
            val scene = Scene(this).start()
            scene.updates.published = "1.2.1"
            scene.isAppFree = false
            advanceTimeBy(enoughToInstall)
            scene.updates.published = null
            advanceTimeBy(AutomaticUpdater.CHECK_INTERVAL)

            scene.updater.installOnQuit()

            scene.updates.installed.shouldBeEmpty()
        }
    }

    test("tries again when there was no network, without a word") {
        runTest {
            val scene = Scene(this).start()
            scene.updates.published = "1.2.1"
            scene.updates.networkFailure = IOException("no network")
            advanceTimeBy(enoughToInstall)
            scene.updates.installed.shouldBeEmpty()

            scene.updates.networkFailure = null
            advanceTimeBy(AutomaticUpdater.RETRY_INTERVAL + 2.minutes)

            scene.updates.installed shouldContainExactly listOf("1.2.1" to AfterUpdate.StayInBackground)
            scene.proposals shouldBe 0
        }
    }

    test("a version that can't be installed doesn't restart the app forever: the user decides") {
        val history = MemoryUpdateHistory()
        // each installation ends with the old version, which starts again
        val starts = List(4) {
            lateinit var scene: Scene
            runTest {
                scene = Scene(this, history).start()
                scene.updates.published = "1.2.1"
                advanceTimeBy(enoughToInstall)
            }
            scene
        }

        starts.map { it.updates.installed.size } shouldBe listOf(1, 1, 0, 0)
        starts.map { it.proposals } shouldBe listOf(0, 0, 1, 1)
        starts.last().updates.manager.newVersionData.value?.version.toString() shouldBe "1.2.1"
    }

    test("the failed version is proposed only once, and the next one is installed") {
        runTest {
            val history = MemoryUpdateHistory().apply { save(UpdateAttempt("1.2.1", 2, 0)) }
            val scene = Scene(this, history).start()
            scene.updates.published = "1.2.1"
            advanceTimeBy(2.days)
            scene.proposals shouldBe 1
            scene.updates.installed.shouldBeEmpty()

            scene.updates.published = "1.2.2"
            advanceTimeBy(AutomaticUpdater.CHECK_INTERVAL + 2.minutes)
            scene.updates.installed shouldContainExactly listOf("1.2.2" to AfterUpdate.StayInBackground)
        }
    }

    test("does nothing when the user has turned it off, and starts as soon as it is turned on") {
        runTest {
            val scene = Scene(this)
            scene.isEnabled.value = false
            scene.updates.published = "1.2.1"
            scene.start()
            advanceTimeBy(2.days)
            scene.updates.checks shouldBe 0

            scene.isEnabled.value = true
            advanceTimeBy(enoughToInstall)
            scene.updates.installed shouldContainExactly listOf("1.2.1" to AfterUpdate.StayInBackground)
        }
    }

    test("forgets the ready version when the user turns it off") {
        runTest {
            val scene = Scene(this).start()
            scene.updates.published = "1.2.1"
            scene.isAppFree = false
            advanceTimeBy(enoughToInstall)
            scene.isEnabled.value = false
            advanceTimeBy(1.minutes)

            scene.updater.installOnQuit()

            scene.updates.installed.shouldBeEmpty()
        }
    }

    test("does not look for versions that can't be installed here") {
        runTest {
            val scene = Scene(this)
            scene.updates.isSupported = false
            scene.start()
            advanceTimeBy(2.days)
            scene.updates.checks shouldBe 0
        }
    }
})
