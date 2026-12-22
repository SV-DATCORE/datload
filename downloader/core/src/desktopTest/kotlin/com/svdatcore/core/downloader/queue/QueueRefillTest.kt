package com.svdatcore.core.downloader.queue

import com.svdatcore.core.downloader.db.DownloadQueuePersistedDataAccess
import com.svdatcore.core.downloader.db.QueueModel
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Collections
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Well under the wait which groups the downloads that stop together. */
private val AT_ONCE = 300.milliseconds
private val AFTER_THE_WAIT = 2.seconds
private val SLOW_STOP = 1.seconds

/** The first files are on the same server. */
private fun serverOf(id: Long) = if (id <= 4) "busy" else "other"

class QueueRefillTest : FunSpec({
    class SavedQueue(private var model: QueueModel) : DownloadQueuePersistedDataAccess {
        override suspend fun setModel(queue: QueueModel) {
            model = queue
        }

        override suspend fun getModel() = model
    }

    suspend fun withQueue(
        items: List<Long>,
        maxConcurrent: Int,
        control: FakeDownloadControl = FakeDownloadControl(),
        block: suspend (queue: DownloadQueue, control: FakeDownloadControl, events: List<QueueEvent>) -> Unit,
    ) {
        val events = Collections.synchronizedList(mutableListOf<QueueEvent>())
        val model = QueueModel(id = 1, name = "main", maxConcurrent = maxConcurrent, queueItems = items)
        val queue = DownloadQueue(model, SavedQueue(model), control, events::add)
        try {
            queue.boot()
            control.awaitListener()
            queue.start()
            eventually(AFTER_THE_WAIT) { control.started.size shouldBe maxConcurrent }
            block(queue, control, events)
        } finally {
            queue.dispose()
        }
    }

    suspend fun withManualQueue(
        items: List<Long>,
        maxConcurrent: Int,
        control: FakeDownloadControl = FakeDownloadControl(),
        block: suspend (queue: ManualDownloadQueue, control: FakeDownloadControl) -> Unit,
    ) {
        val scope = CoroutineScope(Dispatchers.Default)
        val queue = ManualDownloadQueue(control, scope)
        try {
            queue.boot()
            control.awaitListener()
            queue.setMaxConcurrent(maxConcurrent)
            items.forEach(queue::resume)
            eventually(AFTER_THE_WAIT) { control.started.size shouldBe maxConcurrent }
            // the change of the number of downloads is still waiting
            delay(600.milliseconds)
            block(queue, control)
        } finally {
            scope.cancel()
        }
    }

    test("the next file of a queue starts as soon as one is completed") {
        withQueue(listOf(1, 2, 3, 4), maxConcurrent = 2) { _, control, _ ->
            control.complete(1)
            eventually(AT_ONCE) { control.started shouldContainExactlyInAnyOrder listOf(1L, 2, 3) }
            control.complete(3)
            eventually(AT_ONCE) { control.started shouldContainExactlyInAnyOrder listOf(1L, 2, 3, 4) }
        }
    }

    test("the end of a queue is announced once") {
        withQueue(listOf(1, 2), maxConcurrent = 1) { queue, control, events ->
            control.complete(1)
            eventually(AT_ONCE) { control.started shouldContainExactly listOf(1L, 2) }
            control.complete(2)
            eventually(AT_ONCE) { events shouldContainExactly listOf(QueueEvent.OnQueueBecomesEmpty(queue.id)) }

            // nothing new happened in the queue
            queue.setMaxConcurrent(3)
            delay(800.milliseconds)
            events.size shouldBe 1
        }
    }

    test("the place of a file which is removed from the queue is given to the next one") {
        withQueue(listOf(1, 2), maxConcurrent = 1) { queue, control, _ ->
            // it goes on, but without the queue
            queue.removeFromQueue(1)
            eventually(AFTER_THE_WAIT) { control.started shouldContainExactly listOf(1L, 2) }
        }
    }

    test("the end of a queue is not announced because its last file is removed from it") {
        withQueue(listOf(1), maxConcurrent = 1) { queue, _, events ->
            queue.removeFromQueue(listOf(1))
            delay(800.milliseconds)
            events shouldBe emptyList()
        }
    }

    test("a file completed while other ones are being stopped does not start them again") {
        withQueue(listOf(1, 2, 3, 4, 5), maxConcurrent = 3) { _, control, _ ->
            control.cancel(1)
            control.complete(2)
            control.cancel(3)
            eventually(AFTER_THE_WAIT) { control.started shouldContainExactlyInAnyOrder listOf(1L, 2, 3, 4, 5) }
            control.started.groupBy { it }.values.map { it.size }.toSet() shouldBe setOf(1)
        }
    }

    test("a queue is not empty while a file is being stopped to respect the limit") {
        withQueue(listOf(1, 2), maxConcurrent = 2, FakeDownloadControl(SLOW_STOP)) { queue, control, events ->
            queue.setMaxConcurrent(1)
            eventually(AFTER_THE_WAIT) { control.stopped shouldContainExactly listOf(2L) }
            control.complete(1)
            eventually(SLOW_STOP + AFTER_THE_WAIT) { control.started.count { it == 2L } shouldBe 2 }
            // the stop could be announced after the new start
            delay(SLOW_STOP + 700.milliseconds)
            control.started.count { it == 2L } shouldBe 2
            events shouldBe emptyList()
        }
    }

    test("a file refused by a busy server leaves its place to a file of another server") {
        withQueue((1L..6L).toList(), maxConcurrent = 2, FakeDownloadControl(serverOf = ::serverOf)) { _, control, _ ->
            control.refuse(2)
            eventually(AFTER_THE_WAIT) { control.started shouldContainExactlyInAnyOrder listOf(1L, 2, 3) }

            // it gets its place, but there would be one download too many
            control.accept(2)
            eventually(AFTER_THE_WAIT) { control.stopped shouldContainExactly listOf(2L) }
            delay(700.milliseconds)
            control.complete(1)
            eventually(AFTER_THE_WAIT) { control.started.takeLast(1) shouldContainExactly listOf(2L) }
        }
    }

    test("the files of a busy server do not all ask it again and again") {
        withQueue((1L..9L).toList(), maxConcurrent = 1, FakeDownloadControl(serverOf = ::serverOf)) { _, control, _ ->
            control.refuse(1)
            eventually(AFTER_THE_WAIT) { control.started shouldContainExactly listOf(1L, 2) }
            control.refuse(2)
            eventually(AFTER_THE_WAIT) { control.started shouldContainExactly listOf(1L, 2, 3) }
            control.refuse(3)
            // 4 is on the same server as the three ones which wait
            eventually(AFTER_THE_WAIT) { control.started shouldContainExactly listOf(1L, 2, 3, 5) }
        }
    }

    test("a queue is not empty while a file waits for its server") {
        withQueue(listOf(1, 2), maxConcurrent = 2) { queue, control, events ->
            control.refuse(2)
            control.complete(1)
            delay(AFTER_THE_WAIT)
            events shouldBe emptyList()

            control.accept(2)
            control.complete(2)
            eventually(AFTER_THE_WAIT) { events shouldContainExactly listOf(QueueEvent.OnQueueBecomesEmpty(queue.id)) }
        }
    }

    test("a queue also stops the files which wait for their server") {
        withQueue(listOf(1, 2), maxConcurrent = 2) { queue, control, _ ->
            control.refuse(2)
            delay(700.milliseconds)
            queue.stopAsync()
            control.stopped shouldContainExactlyInAnyOrder listOf(1L, 2)
        }
    }

    test("a queue stopped while its files end can start again") {
        // the problem only shows when both happen at the same moment
        repeat(10) {
            val items = (1L..300L).toList()
            withQueue(items, maxConcurrent = 150) { queue, control, _ ->
                coroutineScope {
                    launch(Dispatchers.Default) { items.take(150).forEach { control.complete(it) } }
                    launch(Dispatchers.Default) { queue.stopAsync() }
                }
                queue.stopping shouldBe false
            }
        }
    }

    test("the next manual download starts as soon as one is completed") {
        withManualQueue(listOf(1, 2, 3), maxConcurrent = 1) { _, control ->
            control.started shouldContainExactly listOf(1L)
            control.complete(1)
            eventually(AT_ONCE) { control.started shouldContainExactly listOf(1L, 2) }
            control.complete(2)
            eventually(AT_ONCE) { control.started shouldContainExactly listOf(1L, 2, 3) }
        }
    }

    test("a manual download which is stopped to respect the limit starts again later") {
        withManualQueue(listOf(1, 2), maxConcurrent = 2) { queue, control ->
            queue.setMaxConcurrent(1)
            eventually(AFTER_THE_WAIT) { control.stopped shouldContainExactly listOf(2L) }
            delay(600.milliseconds)
            control.complete(1)
            eventually(AT_ONCE) { control.started.takeLast(1) shouldContainExactly listOf(2L) }
        }
    }

    test("a manual download refused by a busy server leaves its place to one of another server") {
        val control = FakeDownloadControl(serverOf = ::serverOf)
        withManualQueue((1L..6L).toList(), maxConcurrent = 2, control) { queue, _ ->
            control.refuse(2)
            eventually(AFTER_THE_WAIT) { control.started shouldContainExactlyInAnyOrder listOf(1L, 2, 3) }
            // it is shown as a download which tries again, not as one which has not begun
            eventually(AFTER_THE_WAIT) { queue.pendingItems.value shouldContainExactly listOf(4L, 5, 6) }

            control.accept(2)
            eventually(AFTER_THE_WAIT) { control.stopped shouldContainExactly listOf(2L) }
            delay(700.milliseconds)
            control.complete(1)
            eventually(AFTER_THE_WAIT) { control.started.takeLast(1) shouldContainExactly listOf(2L) }
        }
    }

    test("a manual download which is still being stopped is not forgotten when another one ends") {
        withManualQueue(listOf(1, 2, 3), maxConcurrent = 3, FakeDownloadControl(SLOW_STOP)) { queue, control ->
            queue.setMaxConcurrent(2)
            eventually(AFTER_THE_WAIT) { control.stopped shouldContainExactly listOf(3L) }
            control.complete(1)
            eventually(SLOW_STOP + AFTER_THE_WAIT) { control.started.count { it == 3L } shouldBe 2 }
        }
    }
})
