import browser from "webextension-polyfill";
import {fetchPlaylistAsPage} from "~/media/PlaylistLoader";
import {
    DownloadRequest,
    DownloadResult,
    DownloadTarget,
    GetStateRequest,
    OverlayMessages,
    OverlayState
} from "~/overlay/OverlayProtocol";

/** Page side of the conversation with the background. */
export class OverlayClient {
    /** Null when the background is still starting: it sends STATE_CHANGED as soon as it is ready. */
    async getState(documentStartedAt: number): Promise<OverlayState | null> {
        const request: GetStateRequest = {type: OverlayMessages.GET_STATE, documentStartedAt}
        try {
            const state: OverlayState | undefined = await browser.runtime.sendMessage(request)
            return state ?? null
        } catch {
            return null
        }
    }

    async download(target: DownloadTarget): Promise<DownloadResult> {
        const request: DownloadRequest = {type: OverlayMessages.DOWNLOAD, target}
        try {
            const result: DownloadResult | undefined = await browser.runtime.sendMessage(request)
            return result ?? {ok: false, error: "rejected"}
        } catch {
            // after an update, pages opened before it keep a content script that is cut off from the extension
            return {ok: false, error: this.isConnected() ? "rejected" : "reload"}
        }
    }

    listen(onStateChanged: () => void): void {
        browser.runtime.onMessage.addListener((message: unknown) => {
            const {type, url, withCookies} = (message ?? {}) as { type?: unknown, url?: unknown, withCookies?: unknown }
            if (type === OverlayMessages.STATE_CHANGED) {
                onStateChanged()
            } else if (type === OverlayMessages.LOAD_PLAYLIST && typeof url === "string") {
                return fetchPlaylistAsPage(url, withCookies === true)
            }
            return undefined
        })
    }

    /** False in pages opened before an update of the extension: their content script cannot do anything any more. */
    isConnected(): boolean {
        return browser.runtime?.id !== undefined
    }
}
