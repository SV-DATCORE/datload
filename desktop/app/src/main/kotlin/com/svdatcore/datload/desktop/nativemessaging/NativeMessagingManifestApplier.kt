package com.svdatcore.datload.desktop.nativemessaging

import com.svdatcore.datload.desktop.utils.AppInfo
import com.svdatcore.datload.desktop.utils.AppProperties
import com.svdatcore.datload.desktop.utils.isAppInstalled
import com.svdatcore.core.util.createParentDirectories
import com.svdatcore.core.util.deleteIfExists
import com.svdatcore.core.util.desktop.WindowsRegistry
import com.svdatcore.core.util.exists
import com.svdatcore.core.util.platform.Platform
import com.svdatcore.core.util.writeText
import kotlinx.serialization.json.Json
import okio.Path
import okio.Path.Companion.toOkioPath
import org.koin.core.component.KoinComponent
import kotlin.io.path.Path

abstract class NativeMessagingManifestApplier(val json: Json) : KoinComponent {
    protected inline fun <reified T : Any> serialize(data: T): String {
        return json.encodeToString(data)
    }

    abstract fun updateManifests(manifests: NativeMessagingManifests)
    abstract fun removeManifests()

    protected fun writeManifestContent(
        path: Path,
        manifestContent: String
    ) {
        path.createParentDirectories()
        path.writeText(manifestContent)
    }

    companion object {
        fun getForCurrentPlatform(json: Json): NativeMessagingManifestApplier {
            if (!AppInfo.isAppInstalled()) {
                return NoOpNativeMessagingApplier(json)
            }
            return when (AppInfo.platform) {
                Platform.Desktop.Linux -> LinuxNativeMessagingManifestApplier(json)
                Platform.Desktop.MacOS -> MacosNativeMessagingManifestApplier(json)
                Platform.Desktop.Windows -> WindowsNativeMessagingManifestApplier(json)
                Platform.Android -> error("there is no native messaging for android so this code should never used in android")
            }
        }
    }
}

class WindowsNativeMessagingManifestApplier(json: Json) : NativeMessagingManifestApplier(json) {
    private val baseNativeMessagingDir get() = AppInfo.definedPaths.configDir / "native_messaging"
    private val firefoxManifestFile get() = baseNativeMessagingDir / "firefox" / "${AppInfo.packageName}.json"
    private val chromeManifestFile get() = baseNativeMessagingDir / "chrome" / "${AppInfo.packageName}.json"
    private val firefoxRegistryPath get() = "HKCU\\SOFTWARE\\Mozilla\\NativeMessagingHosts\\${AppInfo.packageName}"
    private val chromeRegistryPath get() = "HKCU\\SOFTWARE\\Google\\Chrome\\NativeMessagingHosts\\${AppInfo.packageName}"

    override fun updateManifests(
        manifests: NativeMessagingManifests
    ) {
        writeManifestContent(firefoxManifestFile, serialize(manifests.firefoxNativeMessagingManifest))
        WindowsRegistry.setValueInRegistry(
            path = firefoxRegistryPath,
            key = null,
            value = firefoxManifestFile.toString()
        )

        writeManifestContent(chromeManifestFile, serialize(manifests.chromeNativeMessagingManifest))
        WindowsRegistry.setValueInRegistry(
            path = chromeRegistryPath,
            key = null,
            value = chromeManifestFile.toString()
        )
    }

    override fun removeManifests() {
        firefoxManifestFile.deleteIfExists()
        WindowsRegistry.removePathInRegistry(
            path = firefoxRegistryPath,
        )
        chromeManifestFile.deleteIfExists()
        WindowsRegistry.removePathInRegistry(
            path = chromeRegistryPath,
        )
    }

}

class MacosNativeMessagingManifestApplier(
    json: Json,
    private val userDir: String = AppProperties.userDir,
) : NativeMessagingManifestApplier(json) {

    private val nativeMessagingFileName = "${AppInfo.packageName}.json"

    // firefox and chromium paths are the same just app name is different
    private fun createNativeMessagingPath(appSupportDir: String) =
        Path(
            userDir,
            "Library/Application Support",
            appSupportDir,
            "NativeMessagingHosts",
            nativeMessagingFileName
        ).toOkioPath()

    private val firefoxNativeMessagingPaths = listOf(
        createNativeMessagingPath("Mozilla")
    )

    private val chromiumBasedNativeMessagingPaths = listOf(
        // Brave and Opera read it too
        createNativeMessagingPath("Google/Chrome"),
        createNativeMessagingPath("Chromium"),
    )

    // written only when the browser is there, otherwise it would leave an empty folder of a browser never installed
    private val installedBrowsersNativeMessagingPaths = listOf(
        createNativeMessagingPath("Microsoft Edge"),
        createNativeMessagingPath("Vivaldi"),
    )

    override fun updateManifests(manifests: NativeMessagingManifests) {
        val firefoxManifest = serialize(manifests.firefoxNativeMessagingManifest)
        firefoxNativeMessagingPaths.forEach { path ->
            writeManifestContent(path, firefoxManifest)
        }

        val chromiumManifest = serialize(manifests.chromeNativeMessagingManifest)
        val installedBrowsers = installedBrowsersNativeMessagingPaths.filter { path ->
            val browserDir = path.parent?.parent
            browserDir != null && browserDir.exists()
        }
        (chromiumBasedNativeMessagingPaths + installedBrowsers).forEach { path ->
            writeManifestContent(path, chromiumManifest)
        }
    }

    override fun removeManifests() {
        firefoxNativeMessagingPaths.forEach { path ->
            path.deleteIfExists()
        }

        (chromiumBasedNativeMessagingPaths + installedBrowsersNativeMessagingPaths).forEach { path ->
            path.deleteIfExists()
        }
    }
}

class LinuxNativeMessagingManifestApplier(
    json: Json
) : NativeMessagingManifestApplier(json) {

    private val nativeMessagingFileName = "${AppInfo.packageName}.json"

    private val firefoxNativeMessagingPaths
        get() = listOf(
            Path(
                AppProperties.userDir,
                ".mozilla/native-messaging-hosts",
                nativeMessagingFileName
            ).toOkioPath()
        )


    private fun createChromiumNativeMessagingPath(browserConfigDir: String) = Path(
        AppProperties.userDir,
        ".config",
        browserConfigDir,
        "NativeMessagingHosts",
        nativeMessagingFileName
    ).toOkioPath()

    private val chromiumBasedNativeMessagingPaths
        get() = listOf(
            createChromiumNativeMessagingPath("google-chrome"),
            createChromiumNativeMessagingPath("chromium"),
            createChromiumNativeMessagingPath("BraveSoftware/Brave-Browser"),
            createChromiumNativeMessagingPath("microsoft-edge"),
            createChromiumNativeMessagingPath("vivaldi"),
            createChromiumNativeMessagingPath("opera")
        )

    override fun updateManifests(manifests: NativeMessagingManifests) {
        val firefoxManifest = serialize(manifests.firefoxNativeMessagingManifest)
        firefoxNativeMessagingPaths.forEach { path ->
            writeManifestContent(path, firefoxManifest)
        }

        val chromiumManifest = serialize(manifests.chromeNativeMessagingManifest)
        chromiumBasedNativeMessagingPaths.forEach { path ->
            writeManifestContent(path, chromiumManifest)
        }
    }

    override fun removeManifests() {
        firefoxNativeMessagingPaths.forEach { path ->
            path.deleteIfExists()
        }

        chromiumBasedNativeMessagingPaths.forEach { path ->
            path.deleteIfExists()
        }
    }
}

class NoOpNativeMessagingApplier(
    json: Json
) : NativeMessagingManifestApplier(
    json,
) {
    override fun updateManifests(manifests: NativeMessagingManifests) {
        //no-op
    }

    override fun removeManifests() {
        //no-op
    }
}
