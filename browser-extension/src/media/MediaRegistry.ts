import browser from "webextension-polyfill";
import {InterceptedMediaResult} from "~/linkgrabber/LinkGrabberResponse";
import * as HLSUtils from "~/media/HLSUtils"
import {DetectedMedia, MediaOnTab} from "~/media/MediaOnTab";
import {OnMediaInterceptedFromRequestListener} from "~/media/OnMediaInterceptedFromRequestListener";
import {loadPlaylist} from "~/media/PlaylistLoader";

const NOTIFICATION_DELAY_MS = 150

/** Media detected in every open tab. */
export class MediaRegistry implements OnMediaInterceptedFromRequestListener {
    private readonly tabs = new Map<number, MediaOnTab>()
    private readonly pendingNotifications = new Map<number, ReturnType<typeof setTimeout>>()

    constructor(private readonly onTabChanged: (tabId: number) => void) {
        HLSUtils.parseHLSSilently()
    }

    boot(): void {
        browser.tabs.onRemoved.addListener(tabId => this.removeTab(tabId))
    }

    getMedia(tabId: number, frameId: number): DetectedMedia[] {
        return this.tabs.get(tabId)?.getMediaForFrame(frameId) ?? []
    }

    startDocument(tabId: number, startedAt: number): void {
        this.tabs.get(tabId)?.startDocument(startedAt)
    }

    async onMediaDetected(tabId: number, frameId: number, mediaResult: InterceptedMediaResult): Promise<void> {
        // requests of the extension itself have no tab
        if (tabId >= 0) {
            await this.getOrCreateTab(tabId).process(mediaResult, frameId)
        }
    }

    private getOrCreateTab(tabId: number): MediaOnTab {
        const existing = this.tabs.get(tabId)
        if (existing) {
            return existing
        }
        const created = new MediaOnTab(
            (url, frameId, withCookies) => loadPlaylist(tabId, url, frameId, withCookies),
            () => this.notifySoon(tabId),
        )
        this.tabs.set(tabId, created)
        return created
    }

    private removeTab(tabId: number): void {
        clearTimeout(this.pendingNotifications.get(tabId))
        this.pendingNotifications.delete(tabId)
        this.tabs.get(tabId)?.close()
        this.tabs.delete(tabId)
    }

    /** A stream has many qualities and a file is read in many parts: group the updates. */
    private notifySoon(tabId: number): void {
        if (this.pendingNotifications.has(tabId)) {
            return
        }
        this.pendingNotifications.set(tabId, setTimeout(() => {
            this.pendingNotifications.delete(tabId)
            this.onTabChanged(tabId)
        }, NOTIFICATION_DELAY_MS))
    }
}
