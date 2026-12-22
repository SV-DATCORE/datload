package com.svdatcore.datload.desktop.storage

import com.svdatcore.datload.shared.util.DefinedPaths
import okio.Path

class DesktopDefinedPaths(
    dataDir: Path
) : DefinedPaths(
    dataDir
) {
    val pageStatesStorageFile: Path = configDir.resolve("pageStatesStorage.json")
    val downloadToolsFile: Path = configDir.resolve("downloadTools.json")
    val renderApiFile: Path = optionsDir.resolve("renderApi.txt")

    // optional read only properties file
    val appPropertiesFile = configDir.resolve("app.properties")

    // cached binaries or dlls should be saved here
    val nativeCacheDir: Path = systemDir.resolve("native-cache")

    // yt-dlp, ffmpeg and Deno, installed when the user asks for them
    val youtubeToolsDir: Path = systemDir.resolve("youtube-tools")

    // browsers load the extension from here: they lose it when this path changes
    val browserExtensionDir: Path = dataDir.resolve("browser-extension")
    val browserExtensionGuideShownFile: Path = systemDir.resolve("browser-extension-guide-shown")
}
