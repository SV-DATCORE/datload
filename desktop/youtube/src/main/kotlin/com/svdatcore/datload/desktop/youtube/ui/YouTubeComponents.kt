package com.svdatcore.datload.desktop.youtube.ui

import com.svdatcore.datload.desktop.youtube.tools.ToolboxState
import com.svdatcore.datload.desktop.youtube.tools.YouTubeToolbox
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

/**
 * Installs the programs YouTube needs, outside any window: closing it does not stop the installation.
 */
class YouTubeComponents(
    private val toolbox: YouTubeToolbox,
    private val scope: CoroutineScope,
) {
    val state: StateFlow<ToolboxState> = toolbox.state
    private val _installed = MutableSharedFlow<Unit>()

    /**
     * the links that could not be read can be asked again
     */
    val installed: SharedFlow<Unit> = _installed.asSharedFlow()

    fun install() {
        if (state.value !is ToolboxState.Missing) return
        scope.launch {
            toolbox.install()
            if (state.value is ToolboxState.Ready) _installed.emit(Unit)
        }
    }
}
