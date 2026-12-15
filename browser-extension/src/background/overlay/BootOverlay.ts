import urlMatch from "match-url-wildcard";
import {distinctUntilChanged, map, skip} from "rxjs";
import browser, {Runtime} from "webextension-polyfill";
import {getHeadersForUrl, sendToApp} from "~/background/actions";
import {OverlayService} from "~/background/overlay/OverlayService";
import * as Configs from "~/configs/Config";
import {MEDIA_BLACKLIST_URLS} from "~/media/MediaBlackList";
import {MediaRegistry} from "~/media/MediaRegistry";
import {OverlayMessages} from "~/overlay/OverlayProtocol";

/** Connects the video buttons of every page to the media detection and to the app. */
export function bootOverlay(): MediaRegistry {
    const registry = new MediaRegistry(tabId => void askToRefresh(tabId))
    registry.boot()
    const service = new OverlayService({
        getMedia: (tabId, frameId) => registry.getMedia(tabId, frameId),
        startDocument: (tabId, startedAt) => registry.startDocument(tabId, startedAt),
        isEnabledFor,
        shouldSendHeaders: () => Configs.getLatestConfig().sendHeaders,
        getHeadersForUrl,
        sendToApp,
    })
    browser.runtime.onMessage.addListener(
        (message: unknown, sender: Runtime.MessageSender) => service.handleMessage(message, sender)
    )
    Configs.getOnChanged()
        .pipe(
            map(config => JSON.stringify([config.videoButtonEnabled, config.blacklistedUrls])),
            distinctUntilChanged(),
            skip(1),
        )
        .subscribe(() => void refreshAllTabs())
    // pages opened before the background was ready are still waiting for an answer
    void refreshAllTabs()
    return registry
}

function isEnabledFor(pageUrls: string[]): boolean {
    const {videoButtonEnabled, blacklistedUrls} = Configs.getLatestConfig()
    const ignored = [...MEDIA_BLACKLIST_URLS, ...blacklistedUrls]
    return videoButtonEnabled && !pageUrls.some(url => url !== "" && urlMatch(url, ignored))
}

async function refreshAllTabs(): Promise<void> {
    const tabs = await browser.tabs.query({})
    await Promise.all(tabs.map(tab => tab.id === undefined ? undefined : askToRefresh(tab.id)))
}

/** Every frame asks for its own state again, so no frame receives what another one loaded. */
async function askToRefresh(tabId: number): Promise<void> {
    try {
        await browser.tabs.sendMessage(tabId, {type: OverlayMessages.STATE_CHANGED})
    } catch {
        // expected for tabs without content script: settings, new tab page, stores
    }
}
