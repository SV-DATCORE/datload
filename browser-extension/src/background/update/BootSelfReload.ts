import browser from "webextension-polyfill";
import {SelfReload} from "~/background/update/SelfReload";
import {DisposableFunction} from "~/utils/disposable";

/** The files are on this computer and the one that is read has a few bytes. */
export const CHECK_INTERVAL_MS = 15_000
const SETTLE_DELAY_MS = 2_000
const LAST_TARGET_KEY = "lastReloadBuildId"

/** Puts new versions of the extension to work as soon as they are there. */
export function bootSelfReload(): DisposableFunction {
    // without a listener, the browser waits until the extension sleeps, and this one stays awake
    const installUpdate = () => browser.runtime.reload()
    browser.runtime.onUpdateAvailable.addListener(installUpdate)
    const stopWatching = isManagedByStore() ? () => undefined : watchInstalledFiles()
    return () => {
        stopWatching()
        browser.runtime.onUpdateAvailable.removeListener(installUpdate)
    }
}

/** Stores add this address to the manifest of the extensions they install. */
function isManagedByStore(): boolean {
    return (browser.runtime.getManifest() as { update_url?: string }).update_url !== undefined
}

function watchInstalledFiles(): () => void {
    const selfReload = new SelfReload({
        runningBuildId: process.env.EXTENSION_BUILD_ID!,
        readFile,
        reload: () => browser.runtime.reload(),
        getLastTarget: async () => {
            const stored = await browser.storage.local.get(LAST_TARGET_KEY)
            return (stored[LAST_TARGET_KEY] as string | undefined) ?? null
        },
        setLastTarget: id => browser.storage.local.set({[LAST_TARGET_KEY]: id}),
        waitForCopyToSettle: () => new Promise(resolve => setTimeout(resolve, SETTLE_DELAY_MS)),
    })
    void selfReload.check()
    const interval = setInterval(() => void selfReload.check(), CHECK_INTERVAL_MS)
    return () => clearInterval(interval)
}

async function readFile(name: string): Promise<string | null> {
    try {
        const response = await fetch(browser.runtime.getURL(name), {cache: "no-store"})
        return response.ok ? await response.text() : null
    } catch {
        // browsers refuse the request when the file does not exist
        return null
    }
}
