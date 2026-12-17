package com.svdatcore.core.downloader.queue

import com.svdatcore.core.downloader.DownloadManagerEvents
import com.svdatcore.core.downloader.DownloadManagerMinimalControl
import com.svdatcore.core.downloader.db.DownloadQueuePersistedDataAccess
import com.svdatcore.core.downloader.db.QueueModel
import com.svdatcore.core.downloader.downloaditem.contexts.Queue
import com.svdatcore.core.downloader.downloaditem.contexts.ResumedBy
import com.svdatcore.core.downloader.downloaditem.contexts.StoppedBy
import com.svdatcore.core.downloader.utils.swap
import com.svdatcore.core.downloader.utils.swapped
import com.svdatcore.core.util.coroutines.debounce
import com.svdatcore.core.util.guardedEntry
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds


class DownloadQueue(
    persistedModel: QueueModel,
    val persistedData: DownloadQueuePersistedDataAccess,
    val downloadEvents: DownloadManagerMinimalControl,
    val onQueueEvent: (QueueEvent) -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob())

    //    private val mutex = Mutex()
    private var booted = guardedEntry()

    private val _queueModel = MutableStateFlow(
        persistedModel
    )
    val queueModel = _queueModel.asStateFlow()
    fun getQueueModel() = queueModel.value

    // this must not change
    val id: Long = getQueueModel().id
    private val stopQueueOnEmpty: Boolean
        get() = getQueueModel().stopQueueOnEmpty
    private val maxConcurrent
        get() = getQueueModel().maxConcurrent
    private val scheduleTimes: ScheduleTimes
        get() = getQueueModel().scheduledTimes

    private val activeItems = mutableSetOf<Long>()
    private val canceledItems = mutableSetOf<Long>()
    private val trimmedItems = mutableSetOf<Long>()

    // the server is too busy for them: they ask again by themselves, without the place of a download which can start
    private val waitingItems = mutableSetOf<Long>()

    private val _queueActiveFlow = MutableStateFlow(false)
    val activeFlow = _queueActiveFlow.asStateFlow()
    val isQueueActive: Boolean get() = activeFlow.value

    fun onEvent(event: QueueEvent) {
        this.onQueueEvent(event)
    }

    fun boot() {
        booted.action {
            startListenerJob()
            setupAutoStartAndStop()
            setupAutoSave()
        }
    }

    private fun setupAutoSave() {
        queueModel.onEach {
            persist()
        }.launchIn(scope)
    }

    private fun setupAutoStartAndStop() {
        setUpAutoStartJob()
        setUpAutoStopJob()
    }

    private fun setActive(v: Boolean) {
        _queueActiveFlow.value = v
        if (v) {
//            println("start queue job")
        } else {
//            println("stop queue job")
        }
    }

    @Synchronized
    private fun onDownloadCanceled(id: Long, e: Throwable) {
        val wasWaiting = waitingItems.remove(id)
        val removed = activeItems.remove(id) || wasWaiting
        if (isQueueActive) {
            if (!trimmedItems.remove(id)) {
                canceledItems.add(id)
            }
        }
        shake(
            itemChangeHappened = removed,
        )
    }


    @Synchronized
    private fun onDownloadWaiting(id: Long) {
        if (!activeItems.remove(id)) return
        waitingItems.add(id)
        shake()
    }

    @Synchronized
    private fun onDownloadStarted(id: Long) {
        if (!waitingItems.remove(id)) return
        // being the last one, it is also the one which is stopped if there is no place left
        activeItems.add(id)
        shake()
    }

    @Synchronized
    private fun onDownloadFinished(id: Long) {
        removeFromQueue(id)
        shake(
            itemChangeHappened = true,
            // the next download starts at once, unless other ones are being stopped: see [debouncedShake]
            delayed = isShakePending || trimmedItems.isNotEmpty(),
        )
    }

    @Synchronized
    fun start() {
        if (stopping) return
//        println("on start queue")
        canceledItems.clear()
        trimmedItems.clear()
        ensureBooted()
        setActive(true)
//        println("starting")
        shake(
            delayed = false
        )
        return
    }

    private fun ensureBooted() {
        if (!booted.isDone()) {
            error("queue is not booted!")
        }
    }

    @Synchronized
    private fun shake(
        itemChangeHappened: Boolean = false,
        delayed: Boolean = true,
    ) {
        if (delayed) {
            isShakePending = true
            debouncedShake(itemChangeHappened)
        } else {
            actualShake(itemChangeHappened)
        }
    }

    @Volatile
    private var isShakePending = false

    @Synchronized
    private fun actualShake(
        itemChangeHappened: Boolean = false
    ): Boolean {
        isShakePending = false
//        println("shake queue")
        return when {
            !isQueueActive -> false
            hasNoMoreDownloads() -> {
                if (stopQueueOnEmpty) {
                    stop()
                }
                if (itemChangeHappened) {
                    onEvent(QueueEvent.OnQueueBecomesEmpty(id))
                }
                false
            }

            else -> {
                if (activeItems.size < maxConcurrent) {
                    extend()
                } else if (activeItems.size > maxConcurrent) {
                    trim()
                }
                true
            }
        }
    }

    private fun hasNoMoreDownloads(): Boolean =
        activeItems.isEmpty() && waitingItems.isEmpty() &&
                // they take their turn again once they are really stopped
                trimmedItems.isEmpty() &&
                getDownloadableItemFromQueue() == null

    // Note: it mostly happens in ManualDownloadQueue. couldn't fully reproduce it here yet. adding it just for safety.
    // If multiple downloads are canceled at the same time, multiple `shake` calls may occur.
    // In these situations, there is an issue where other downloads might resume
    // (even though they are already being stopped but their events have not been received yet).
    // So we use a debounced call to ensure all events are received first.
    val debouncedShake = scope.debounce(
        fn = ::actualShake,
        delayMillis = 500,
        previousValueMerge = { wasItemChangeHappened, itemChangeHappened ->
            wasItemChangeHappened || itemChangeHappened
        }
    )

    private var listenerJob: Job? = null
    private fun startListenerJob() {
        listenerJob = downloadEvents.listOfJobsEvents.onEach {
            if (!getQueueModel().queueItems.contains(it.downloadItem.id)) {
                //skip this event
                return@onEach
            }
//            println("we (${getQueueModel().name}) found ${it.downloadItem.id} in ${getQueueModel().queueItems} command ${it}")
            when (it) {
                is DownloadManagerEvents.OnJobAdded -> {
                }

                is DownloadManagerEvents.OnJobCanceled -> onDownloadCanceled(
                    it.downloadItem.id,
                    it.e
                )

                is DownloadManagerEvents.OnJobCompleted -> onDownloadFinished(it.downloadItem.id)
                is DownloadManagerEvents.OnJobStarted -> onDownloadStarted(it.downloadItem.id)
                is DownloadManagerEvents.OnJobWaiting -> onDownloadWaiting(it.downloadItem.id)
                is DownloadManagerEvents.OnJobStarting -> {}
                is DownloadManagerEvents.OnJobChanged -> {}
                is DownloadManagerEvents.OnJobRemoved -> onDownloadRemoved(it.downloadItem.id)
            }
        }.launchIn(scope)
    }

    private var autoStartJob: Job? = null
    private fun cancelAutoStartJob() {
        autoStartJob?.cancel()
        autoStartJob = null
    }

    private fun setUpAutoStartJob() {
        cancelAutoStartJob()
        val scheduleTimes = scheduleTimes
        if (scheduleTimes.enabledStartTime) {
            autoStartJob = scope.launch {
                val now = System.currentTimeMillis()
                delay((scheduleTimes.getNearestTimeToStart() - now).milliseconds)
                val wasActive = isQueueActive
                onEvent(QueueEvent.OnQueueStartTimeReached(id, wasActive))
                start()
                //wait a little
                delay(1.seconds)
                //for tomorrow
                setUpAutoStartJob()
            }
        }
    }

    private var autoStopJob: Job? = null
    private fun cancelAutoStopJob() {
        autoStopJob?.cancel()
        autoStopJob = null
    }

    private fun setUpAutoStopJob() {
        cancelAutoStopJob()
        val scheduleTimes = scheduleTimes
        if (scheduleTimes.enabledEndTime) {
            autoStopJob = scope.launch {
                val now = System.currentTimeMillis()
                delay((scheduleTimes.getNearestTimeToStop() - now).milliseconds)
                val wasActive = isQueueActive
                onEvent(QueueEvent.QueueEndTimeReached(id, wasActive))
                stop()
                //wait a little
                delay(1.seconds)
                //for tomorrow
                setUpAutoStopJob()
            }
        }
    }


    private fun onDownloadRemoved(id: Long) {
        removeFromQueue(id)
    }

    fun stop() {
        scope.launch {
//            println("stopping")
            stopAsync()
        }
    }

    @Volatile
    var stopping = false
    suspend fun stopAsync() {
        val itemsToStop = synchronized(this) {
            if (stopping) return
            setActive(false)
            stopping = true
            // the downloads which end in the meantime change the original set
            activeItems + waitingItems
        }
        try {
            itemsToStop.map {
                scope.async {
                    runCatching { downloadEvents.stopJob(it, StoppedBy(me)) }
                }
            }.awaitAll()
        } finally {
            // the queue can never start again without this
            stopping = false
        }
    }


    fun setScheduledTimes(
        updater: ScheduleTimes.() -> ScheduleTimes
    ) {
        _queueModel.update {
            it.copy(scheduledTimes = updater(it.scheduledTimes))
        }
        setupAutoStartAndStop()
    }

    fun setName(newValue: String) {
        _queueModel.update {
            it.copy(name = newValue)
        }
    }

    fun setMaxConcurrent(value: Int) {
        _queueModel.update {
            it.copy(maxConcurrent = value)
        }
        shake()
    }

    fun setStopQueueOnEmpty(enabled: Boolean) {
        _queueModel.update {
            it.copy(
                stopQueueOnEmpty = enabled
            )
        }
        shake()
    }

    fun move(listOfIds: List<Long>, diff: Int) {
        if (diff == 0) return
        _queueModel.update { q ->
            val movingIndexes = listOfIds.mapNotNull {
                q.queueItems.indexOf(it).takeIf { index -> index != -1 }
            }
                //from big to small
                .sortedDescending()
                .let {
                    if (diff < 0) it.reversed()
                    else it
                }
            if (movingIndexes.isEmpty()) {
                return@update q
            }
            val m = q.queueItems.toMutableList()
            val queueIndices = q.queueItems.indices
            val dontMovedPositions = mutableSetOf<Int>()
//            println("moving indexes $movingIndexes")
            for (index in movingIndexes) {
                val newPosition = index + diff
                //don't move out of list index
                if (newPosition !in queueIndices) {
//                    println("we don't move index $index to $newPosition")
                    dontMovedPositions.add(index)
                    continue
                }
                //we don't want to swap to an item that already wants swap
                if (newPosition in dontMovedPositions) {
//                    println("we don't move index $index to $newPosition cause of $dontMovedPositions")
                    dontMovedPositions.add(index)
                    continue
                }
                m.swap(index, newPosition)
            }
            q.copy(
                queueItems = m.toList()
            )
        }
    }

    fun moveUp(listOfIds: List<Long>) {
        move(listOfIds, -1)
    }

    fun moveDown(listOfIds: List<Long>) {
        move(listOfIds, 1)
    }

    fun swapOrders(order: Int, toOrder: (List<Long>) -> Int) {
        _queueModel.update {
            it.copy(
                queueItems = it.queueItems.swapped(order, toOrder(it.queueItems))
            )
        }
    }

    fun swapQueueItem(item: Long, toPosition: (List<Long>) -> Int) {
        _queueModel.update {
            val q = it.queueItems
            val currentIndex = q.indexOf(item).takeIf { it >= 0 }
            if (currentIndex == null) {
                it
            } else {
                val swapToThisPosition = toPosition(q)
                val modifiedItems = q
                    .swapped(currentIndex, swapToThisPosition)
                it.copy(
                    queueItems = modifiedItems
                )
            }

        }
//        println("going to swipe $currentIndex , ${queue.size}")
    }


    private fun trim() {
        val count = activeItems.size - maxConcurrent
        repeat(count) {
            if (!removeAnActiveQueueItem()) {
                return
            }
        }
    }

    private val me by lazy { Queue(id) }
    private fun removeAnActiveQueueItem(): Boolean {
        val id = activeItems.lastOrNull() ?: return false
        trimmedItems.add(id)
        val result = activeItems.remove(id)
        scope.launch { downloadEvents.stopJob(id, StoppedBy(me)) }
        return result
    }

    private fun extend() {
        repeat(maxConcurrent - activeItems.size) {
            val queueItemStarted = downloadAQueueItemIfPossible()
            if (!queueItemStarted) {
                return
            }
        }
    }

    /**
     * @return is any item from queue started ?
     */
    private fun downloadAQueueItemIfPossible(): Boolean {
        return getDownloadableItemFromQueue()?.let {
            activeItems.add(it)
            scope.launch {
                downloadEvents.startJob(it, ResumedBy(me))
            }
            true
        } ?: false
    }

    private fun getDownloadableItemFromQueue(): Long? {
//        println(queue)
        return getQueueModel().queueItems.firstOrNull {
            when {
                it in activeItems -> {
//                    println("it is not in active items")
                    false
                }

                it in canceledItems -> {
//                    println("it is in canceled items")
                    false
                }

                // its stop is not announced yet, it would be taken for the one of the new start
                it in trimmedItems -> false
                it in waitingItems -> false

                !downloadEvents.canActivateJob(it) -> {
//                    println("it is not cultivatable")
                    false
                }

                downloadEvents.isServerTooBusyFor(it, waitingItems) -> false

                else -> true
            }
        }.also {
//            println("found downloadable queue item $it")
        }
    }


    private suspend fun persist() {
        val queue = getQueueModel()
        persistedData.setModel(queue)
    }

    //    suspend fun swapQueueItemToEnd(item: Long){
//        val currentIndex = queue.indexOf(item).takeIf { it > 0 } ?: return
//        queue.removeAt(currentIndex)
//        queue.add(item)
//        saveQueue()
//    }

    fun getOrder(item: Long): Int {
        return getQueueModel().queueItems.indexOf(item)
    }

    fun getQueueItemFromOrder(order: Int): Long {
        return getQueueModel().queueItems.toList()[order]
    }

    suspend fun addToQueue(item: Long) {
        _queueModel.update {
            it.copy(
                queueItems = it.queueItems
                    .plus(item)
                    .distinct()
            )
        }
        shake(
            itemChangeHappened = true
        )
    }

    @Synchronized
    fun clearQueue() {
        _queueModel.update {
            it.copy(queueItems = emptyList())
        }
        activeItems.clear()
        canceledItems.clear()
        trimmedItems.clear()
        waitingItems.clear()
    }

    @Synchronized
    fun removeFromQueue(ids: List<Long>) {
        _queueModel.update {
            it.copy(
                queueItems = it.queueItems.filter {
                    it !in ids
                }.distinct()
            )
        }
        for (id in ids) {
            activeItems.remove(id)
            canceledItems.remove(id)
            trimmedItems.remove(id)
            waitingItems.remove(id)
        }
    }

    fun removeFromQueue(id: Long) {
        removeFromQueue(listOf(id))
    }

    fun dispose() {
        cancelAutoStartJob()
        cancelAutoStopJob()
        listenerJob?.cancel()
        scope.cancel()
        listenerJob = null
    }
}
