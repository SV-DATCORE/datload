package com.svdatcore.datload.desktop.deeplink

import com.svdatcore.core.util.desktop.WindowsRegistry
import com.svdatcore.core.util.torrent.TorrentLink

/**
 * Makes Windows offer the app for the magnet links and the .torrent files. The installer does the same.
 *
 * Another torrent app stays the one that opens them: it is up to the user to change that in the settings of Windows.
 *
 * @param command what Windows runs, "%1" is the link or the path of the file
 * @param classes where the associations of this user are
 * @param allClasses the same, with the ones of the whole computer
 */
internal class WindowsTorrentAssociation(
    private val command: String,
    private val classes: String = "HKCU\\Software\\Classes",
    private val allClasses: String = "HKCR",
) {
    private val fileType = "$classes\\$FILE_TYPE"
    private val extension = "$classes\\$EXTENSION"
    private val openWith = "$extension\\OpenWithProgids"

    fun register() {
        WindowsRegistry.setValueInRegistry(fileType, null, "Torrent")
        WindowsRegistry.setValueInRegistry("$fileType\\$OPEN_COMMAND", null, command)
        WindowsRegistry.setValueInRegistry(openWith, FILE_TYPE, "")
        if (isFree("$allClasses\\$EXTENSION")) WindowsRegistry.setValueInRegistry(extension, null, FILE_TYPE)
        if (isFree("$allClasses\\$SCHEME\\$OPEN_COMMAND")) {
            WindowsRegistry.setValueInRegistry("$classes\\$SCHEME", null, "URL:Magnet")
            WindowsRegistry.setValueInRegistry("$classes\\$SCHEME", "URL Protocol", "")
            WindowsRegistry.setValueInRegistry("$classes\\$SCHEME\\$OPEN_COMMAND", null, command)
        }
    }

    fun unregister() {
        WindowsRegistry.removePathInRegistry(fileType)
        WindowsRegistry.removeValueInRegistry(openWith, FILE_TYPE)
        if (WindowsRegistry.getValueInRegistry(extension, null) == FILE_TYPE) {
            WindowsRegistry.removeValueInRegistry(extension, null)
        }
        if (WindowsRegistry.getValueInRegistry("$classes\\$SCHEME\\$OPEN_COMMAND", null) == command) {
            WindowsRegistry.removePathInRegistry("$classes\\$SCHEME")
        }
    }

    private fun isFree(path: String) = WindowsRegistry.getValueInRegistry(path, null).isNullOrBlank()

    private companion object {
        const val EXTENSION = ".${TorrentLink.FILE_EXTENSION}"
        const val FILE_TYPE = "Datload.Torrent"
        const val SCHEME = "magnet"
        const val OPEN_COMMAND = "shell\\open\\command"
    }
}
