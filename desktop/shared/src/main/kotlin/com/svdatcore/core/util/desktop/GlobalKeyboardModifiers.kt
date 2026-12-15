package com.svdatcore.core.util.desktop

import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.platform.WindowInfo
import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.platform.isMac

fun isCtrlPressed(windowInfo: WindowInfo): Boolean {
    val keyboardModifiers = windowInfo.keyboardModifiers
    return if (Platform.isMac()) {
        keyboardModifiers.isMetaPressed
    } else {
        keyboardModifiers.isCtrlPressed
    }
}

fun isShiftPressed(windowInfo: WindowInfo): Boolean {
    return windowInfo.keyboardModifiers.isShiftPressed
}
