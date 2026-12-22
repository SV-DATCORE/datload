package com.svdatcore.datload.desktop.clipboard

import com.sun.jna.Function
import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.platform.isWindows
import com.svdatcore.datload.shared.util.ClipboardUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.transformLatest
import java.awt.KeyboardFocusManager
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

interface WatchedClipboard {
    /** changes with each copy */
    fun version(): Any?

    /** @return null when it is not a text, or when it was copied from Datload */
    fun read(): String?
}

/** Says each time the user copies the link of a file. */
class ClipboardWatcher(
    private val isEnabled: Flow<Boolean>,
    private val clipboard: WatchedClipboard = SystemWatchedClipboard,
    private val interval: Duration = 700.milliseconds,
    private val isWantedFile: (String) -> Boolean,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    val copiedLinks: Flow<List<String>> = isEnabled.distinctUntilChanged()
        .transformLatest { if (it) watch() }
        .flowOn(Dispatchers.IO)

    private suspend fun FlowCollector<List<String>>.watch() {
        // what was copied before is not a request
        var handled = clipboard.version()
        var previous = handled
        while (true) {
            delay(interval)
            val version = clipboard.version()
            // a program can write several times for a single copy
            if (version != handled && version == previous) {
                handled = version
                val links = clipboard.read()?.let { CopiedLinks.of(it, isWantedFile) }.orEmpty()
                if (links.isNotEmpty()) emit(links)
            }
            previous = version
        }
    }
}

object SystemWatchedClipboard : WatchedClipboard {
    /** Windows counts the copies: there is no need to read a content which may be large. */
    private val sequenceNumber: Function? by lazy {
        if (!Platform.isWindows()) return@lazy null
        runCatching { Function.getFunction("user32", "GetClipboardSequenceNumber") }.getOrNull()
    }

    override fun version(): Any? = sequenceNumber?.invokeInt(emptyArray()) ?: ClipboardUtil.read()

    override fun read(): String? {
        val isInDatload = KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow != null
        if (isInDatload) return null
        return ClipboardUtil.read()?.takeIf { it != ClipboardUtil.textCopiedHere }
    }
}
