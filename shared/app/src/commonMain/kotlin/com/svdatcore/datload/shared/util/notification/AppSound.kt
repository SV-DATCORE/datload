package com.svdatcore.datload.shared.util.notification

import com.svdatcore.datload.resources.DatloadSounds
import com.svdatcore.datload.shared.ui.widget.NotificationType

/**
 * What the user hears. The sounds are the ones of Datload, made by `scripts/branding/generate_sounds.py`,
 * and the user can replace each of them in the settings.
 */
enum class AppSound(private val fileName: String) {
    /** a window that opens by itself, on a computer */
    Popup("popup"),
    Added("added"),
    Finished("finished"),
    Error("error"),
    Notice("notice");

    fun readFile(): ByteArray = DatloadSounds.read(fileName)

    companion object {
        fun of(type: NotificationType): AppSound = when (type) {
            NotificationType.Error -> Error
            NotificationType.Success -> Finished
            NotificationType.Warning,
            is NotificationType.Loading,
            NotificationType.Info -> Notice
        }
    }
}
