import {NetworkError} from "~/backend/BackendError";
import {parseOverlayRequest} from "~/background/overlay/OverlayRequestSchema";
import {DownloadRequestExtraInfo} from "~/interfaces/DownloadRequestExtraInfo";
import {DownloadRequestHeaders, DownloadRequestItem} from "~/interfaces/DownloadRequestItem";
import {DetectedMedia} from "~/media/MediaOnTab";
import {isYouTubeUrl} from "~/media/MediaBlackList";
import {createStreamFileName, toOverlayMedia} from "~/media/MediaPresentation";
import {DownloadResult, DownloadTarget, OverlayMessages, OverlayState} from "~/overlay/OverlayProtocol";

export interface OverlayServiceDependencies {
    getMedia(tabId: number, frameId: number): DetectedMedia[]
    startDocument(tabId: number, startedAt: number): void
    isEnabledFor(pageUrls: string[]): boolean
    shouldSendHeaders(): boolean
    getHeadersForUrl(url: string, tabId: number): Promise<DownloadRequestHeaders | null>
    sendToApp(items: DownloadRequestItem[], extraInfo: DownloadRequestExtraInfo): Promise<boolean>
}

/** The frame that sent a message, as reported by the browser. */
interface FrameContext {
    tabId: number
    frameId: number
    frameUrl: string
    page: { url: string, title: string }
}

interface MessageSender {
    tab?: { id?: number, url?: string, title?: string }
    frameId?: number
    url?: string
}

const MAIN_FRAME = 0

/** Answers the video buttons: what can be downloaded in their frame, and "send this one to Datload". */
export class OverlayService {
    constructor(private readonly dependencies: OverlayServiceDependencies) {
    }

    /** Returns undefined when the message is not for this service, so that other listeners can answer. */
    handleMessage(message: unknown, sender: MessageSender): Promise<OverlayState | DownloadResult> | undefined {
        const request = parseOverlayRequest(message)
        const frame = toFrameContext(sender)
        if (!request || !frame) {
            return undefined
        }
        if (request.type === OverlayMessages.DOWNLOAD) {
            return this.download(request.target, frame)
        }
        if (frame.frameId === MAIN_FRAME) {
            this.dependencies.startDocument(frame.tabId, request.documentStartedAt)
        }
        return Promise.resolve(this.getState(frame))
    }

    private getState({tabId, frameId, frameUrl, page}: FrameContext): OverlayState {
        if (!this.dependencies.isEnabledFor([page.url, frameUrl])) {
            return {enabled: false, media: []}
        }
        return {enabled: true, media: this.dependencies.getMedia(tabId, frameId).map(toOverlayMedia)}
    }

    private async download(target: DownloadTarget, frame: FrameContext): Promise<DownloadResult> {
        try {
            const item = await this.createItem(target, frame)
            if (!item) {
                return {ok: false, error: "gone"}
            }
            const accepted = await this.dependencies.sendToApp([item], {tabId: frame.tabId})
            return accepted ? {ok: true} : {ok: false, error: "rejected"}
        } catch (error: unknown) {
            console.warn("Datload did not take the video", error)
            return {ok: false, error: error instanceof NetworkError ? "unreachable" : "rejected"}
        }
    }

    private async createItem(target: DownloadTarget, frame: FrameContext): Promise<DownloadRequestItem | null> {
        const media = this.dependencies.getMedia(frame.tabId, frame.frameId)
        const known = target.kind === "media"
            ? media.find(item => item.id === target.id)
            : media.find(item => item.url === target.url)
        if (known?.unavailable) {
            return null
        }
        const link = known?.url ?? (target.kind === "direct" ? target.url : null)
        if (link === null || !isWebUrl(link) || isYouTubeUrl(link) ||
            !this.dependencies.isEnabledFor([frame.page.url, frame.frameUrl])) {
            return null
        }
        const isStream = known?.type === "hls"
        return {
            link,
            type: isStream ? "hls" : "http",
            downloadPage: frame.page.url || null,
            description: null,
            suggestedName: isStream ? createStreamFileName(known, frame.page) : null,
            headers: await this.getHeaders(link, known, frame),
        }
    }

    private async getHeaders(
        link: string, known: DetectedMedia | undefined, frame: FrameContext,
    ): Promise<DownloadRequestHeaders | null> {
        if (!this.dependencies.shouldSendHeaders()) {
            return null
        }
        if (known) {
            return known.requestHeaders
        }
        const headers = await this.dependencies.getHeadersForUrl(link, frame.tabId)
        const referrer = getReferrer(isWebUrl(frame.frameUrl) ? frame.frameUrl : frame.page.url, link)
        return referrer ? {...headers, Referer: referrer} : headers
    }
}

function toFrameContext({tab, frameId, url}: MessageSender): FrameContext | null {
    if (tab?.id === undefined || frameId === undefined) {
        return null
    }
    return {
        tabId: tab.id,
        frameId,
        frameUrl: url ?? "",
        page: {url: tab.url ?? url ?? "", title: tab.title ?? ""},
    }
}

/** Same rule as browsers: other websites only learn the origin of the page. */
function getReferrer(pageUrl: string, link: string): string | null {
    if (!isWebUrl(pageUrl)) {
        return null
    }
    const page = new URL(pageUrl)
    return page.origin === new URL(link).origin ? `${page.origin}${page.pathname}${page.search}` : `${page.origin}/`
}

function isWebUrl(url: string): boolean {
    return URL.canParse(url) && /^https?:$/.test(new URL(url).protocol)
}
