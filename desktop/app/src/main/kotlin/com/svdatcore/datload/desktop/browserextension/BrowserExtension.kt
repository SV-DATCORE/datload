package com.svdatcore.datload.desktop.browserextension

import com.svdatcore.core.util.logger.thisLogger
import com.svdatcore.datload.desktop.window.Browser
import com.svdatcore.datload.shared.util.BrowserIntegrationModel
import com.svdatcore.datload.shared.util.BrowserType
import java.io.File
import java.io.IOException

/** A browser of this computer that accepts the extension from a folder. */
data class ExtensionBrowser(
    val type: BrowserType,
    /** Browsers only open this page when the user types its address: programs are sent to an empty tab. */
    val extensionsPage: String,
)

private val extensionsPages = mapOf(
    BrowserType.Chrome to "chrome://extensions",
    BrowserType.Edge to "edge://extensions",
    BrowserType.Opera to "opera://extensions",
)

/**
 * Brings the browser extension to the user, as far as browsers allow it: only the ones that come from a store can be
 * added by an installer. Until then the user adds the folder kept by [files] once, and the extension updates itself.
 */
class BrowserExtension(
    private val files: BrowserExtensionFiles,
    integrations: List<BrowserIntegrationModel>,
    /** Exists when the user has already seen the guide. */
    private val guideShownFile: File,
    private val isInstalled: (BrowserType) -> Boolean = { Browser.getBrowserByType(it)?.isInstalled() == true },
) {
    private val logger = thisLogger()
    private val browsersInStore = integrations.filter { it.url != null }.map { it.type }.toSet()
    private var isReady = false
    val directory get() = files.directory

    fun boot() {
        try {
            val update = files.update()
            logger.i { "browser extension: $update" }
            isReady = update != BrowserExtensionUpdate.NotPackaged
        } catch (e: Exception) {
            logger.e(e) { "can't update the browser extension" }
        }
    }

    /** Installed browsers that do not get the extension from a store. */
    fun getBrowsersToAddByHand(): List<ExtensionBrowser> = extensionsPages
        .filterKeys { it !in browsersInStore && isInstalled(it) }
        .map { (type, page) -> ExtensionBrowser(type, page) }

    /** True only once: the app then shows the guide by itself. */
    fun takeGuideOffer(): Boolean {
        if (!isReady || guideShownFile.exists()) {
            return false
        }
        val isInNoStore = extensionsPages.keys.none { it in browsersInStore }
        // Brave and Vivaldi are not detected: without a store, the guide is the only help their users have
        if (!isInNoStore && getBrowsersToAddByHand().isEmpty()) {
            return false
        }
        return rememberThatGuideIsShown()
    }

    /** Without this memory the guide would come back at every start: it is then better not to show it. */
    private fun rememberThatGuideIsShown(): Boolean = try {
        guideShownFile.parentFile.mkdirs()
        guideShownFile.createNewFile()
    } catch (e: IOException) {
        logger.e(e) { "can't remember that the guide of the browser extension is shown" }
        false
    }
}
