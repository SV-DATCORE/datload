package com.svdatcore.datload.desktop.updater

import java.awt.Window

/**
 * Tells when the app can restart in the background without taking anything away from the user. It works without any
 * window, with or without its tray icon, until the user quits it.
 *
 * @param isBusy true while the app works for the user
 */
class RestartMoment(
    private val openWindows: () -> Int = { Window.getWindows().count { it.isShowing } },
    private val isBusy: () -> Boolean,
) {
    fun canRestartUnseen() = openWindows() == 0 && !isBusy()
}
