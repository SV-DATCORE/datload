import browser, {Tabs} from "webextension-polyfill";

// given by Firefox to the tabs that are neither private nor in a container
const FIREFOX_MAIN_STORE = "firefox-default"

/**
 * The background uses the cookies of the main profile, but private windows and Firefox containers have their own.
 * Returns undefined when the tab uses those of the main profile, and null when its cookies cannot be found.
 */
export async function getSeparateCookieStore(tabOrId: Tabs.Tab | number): Promise<string | null | undefined> {
    try {
        const tab = typeof tabOrId === "number" ? await browser.tabs.get(tabOrId) : tabOrId
        // only Firefox gives the store of a tab
        if (tab.cookieStoreId) {
            return tab.cookieStoreId === FIREFOX_MAIN_STORE ? undefined : tab.cookieStoreId
        }
        if (!tab.incognito) {
            return undefined
        }
        const stores = await browser.cookies.getAllCookieStores()
        return stores.find(({tabIds}) => tab.id !== undefined && tabIds.includes(tab.id))?.id ?? null
    } catch {
        // the tab is gone, so nothing tells whether it was private
        return null
    }
}
