package buildlogic

import org.gradle.api.provider.ProviderFactory

private val STORE_ID = Regex("[a-p]{32}")

/**
 * The browser extension in the stores, from gradle.properties. See "Publier" in browser-extension/README.md.
 *
 * @property id given by the store as soon as a draft is sent: the app must accept it before the review. Empty without it.
 * @property publishedId the same id once everyone can install the extension, empty until then.
 */
class BrowserExtensionStore(val id: String, isPublished: Boolean) {
    val publishedId = if (isPublished) id else ""
}

class BrowserExtensionStores(private val providers: ProviderFactory) {
    val chrome = readStore("CHROME_STORE")
    val edge = readStore("EDGE_STORE")

    private fun readStore(name: String): BrowserExtensionStore {
        val id = readProperty("${name}_ID")
        require(id.isEmpty() || id.matches(STORE_ID)) { "BROWSER_EXTENSION.${name}_ID is not an id of a store: $id" }
        val isPublished = readProperty("${name}_PUBLISHED").toBooleanStrict()
        require(!isPublished || id.isNotEmpty()) { "BROWSER_EXTENSION.${name}_PUBLISHED needs the id of the extension" }
        return BrowserExtensionStore(id, isPublished)
    }

    private fun readProperty(name: String) = providers.gradleProperty("BROWSER_EXTENSION.$name").get().trim()
}
