package com.svdatcore.datload.desktop.pages.queue

import androidx.compose.runtime.Composable
import androidx.compose.ui.window.v2.rememberWindowState
import com.svdatcore.datload.desktop.AppComponent
import com.svdatcore.datload.desktop.window.custom.CustomWindow
import com.svdatcore.datload.desktop.window.custom.rememberWindowController
import com.svdatcore.datload.shared.util.mvi.HandleEffects
import com.svdatcore.datload.shared.util.rememberChild
import com.svdatcore.datload.resources.Res
import com.svdatcore.core.util.compose.resources.myStringResource

@Composable
fun QueuesWindow(appComponent: AppComponent) {
    appComponent.showQueuesSlot.rememberChild()?.let {
        QueuesWindow(it)
    }
}


@Composable
private fun QueuesWindow(queuesComponent: QueuesComponent) {
    val state = rememberWindowState()
    CustomWindow(
        state = state,
        onCloseRequest = queuesComponent.close,
        windowController = rememberWindowController(
            title = myStringResource(Res.string.queues),
        ),
    ) {
        HandleEffects(queuesComponent) {
            if (it == QueuesComponentEffects.ToFront) {
                state.requestMinimized(false)
                window.toFront()
            }
        }
        QueuePage(queuesComponent)
    }
}
