import browser, {Runtime} from "webextension-polyfill";
import {STORED_SETTING_KEYS} from "~/configs/Config";
import {CHROME_STORE_EXTENSION_ID, UNPACKED_EXTENSION_ID} from "~/manifest/ExtensionIdentity";
import {DisposableFunction} from "~/utils/disposable";

/** The user can add the extension of the store at any moment. Asking an extension that is not there costs nothing. */
export const HANDOVER_INTERVAL_MS = 15_000
const HANDOVER_TYPE = "datload-handover"

interface HandoverAnswer {
    accepted: true
}

/**
 * Datload used to be added by hand, from a folder. For the browser, the one of the store is another extension:
 * with both, each video has two buttons and each download is sent twice. So the one added by hand gives its settings
 * to the one of the store, then removes itself.
 */
export function bootStoreHandover(): DisposableFunction {
    return browser.runtime.id === UNPACKED_EXTENSION_ID ? offerToStoreExtension() : acceptFromUnpackedExtension()
}

function offerToStoreExtension(): DisposableFunction {
    void handOver()
    const interval = setInterval(() => void handOver(), HANDOVER_INTERVAL_MS)
    return () => clearInterval(interval)
}

async function handOver(): Promise<void> {
    if (!await isAcceptedByStoreExtension()) {
        return
    }
    try {
        // allowed without the "management" permission
        await browser.management.uninstallSelf()
    } catch (e) {
        console.log("can't remove the extension added by hand", e)
    }
}

async function isAcceptedByStoreExtension(): Promise<boolean> {
    try {
        const settings = await browser.storage.local.get(STORED_SETTING_KEYS)
        const answer = await browser.runtime.sendMessage(CHROME_STORE_EXTENSION_ID, {type: HANDOVER_TYPE, settings})
        return (answer as HandoverAnswer | undefined)?.accepted === true
    } catch {
        // it is not installed, it is turned off, or its version is too old to answer
        return false
    }
}

function acceptFromUnpackedExtension(): DisposableFunction {
    const listener = (message: unknown, sender: Runtime.MessageSender): Promise<HandoverAnswer> | undefined => {
        // any extension can send a message here
        if (sender.id !== UNPACKED_EXTENSION_ID || !isRecord(message) || message.type !== HANDOVER_TYPE) {
            return undefined
        }
        return takeSettings(message.settings).then(() => ({accepted: true}))
    }
    browser.runtime.onMessageExternal.addListener(listener)
    return () => browser.runtime.onMessageExternal.removeListener(listener)
}

/** The values are checked when they are read, see Config.ts. */
async function takeSettings(settings: unknown): Promise<void> {
    if (!isRecord(settings)) {
        return
    }
    const ownSettings = await browser.storage.local.get(STORED_SETTING_KEYS)
    const missingSettings = Object.fromEntries(STORED_SETTING_KEYS
        .filter(key => key in settings && !(key in ownSettings))
        .map(key => [key, settings[key]]))
    if (Object.keys(missingSettings).length > 0) {
        await browser.storage.local.set(missingSettings)
    }
}

function isRecord(value: unknown): value is Record<string, unknown> {
    return typeof value === "object" && value !== null
}
