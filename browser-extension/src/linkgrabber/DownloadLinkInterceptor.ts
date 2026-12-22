import * as Configs from "~/configs/Config";
import {getLatestConfig} from "~/configs/Config";
import {inRange} from "~/utils/NumberUtils";
import {DownloadRequestHeaders, DownloadRequestItem} from "~/interfaces/DownloadRequestItem";
import {addDownload, getHeadersForUrl, sendToApp} from "~/background/actions";
import {run} from "~/utils/ScopeFunctions";
import {Downloads, Tabs, WebRequest} from "webextension-polyfill";
import browser from "webextension-polyfill";
import {isChrome} from "~/utils/ExtensionInfo";
import urlMatch from "match-url-wildcard"
import {getTotalSize, isPlayableFile, isPlaylist} from "~/media/MediaHeaders";
import {hasDownloadableAnswer} from "~/media/MediaRequest";
import {InterceptedMediaResult,} from "~/linkgrabber/LinkGrabberResponse";
import * as DateUtils from "~/utils/DateUtils";

import {OnMediaInterceptedFromRequestListener} from "~/media/OnMediaInterceptedFromRequestListener";
import {isYouTubeUrl} from "~/media/MediaBlackList";
import {getContentLength, getContentType} from "~/utils/HeaderUtils";
import {getFileExtension, getFileFromHeaders, getFileFromUrl} from "~/utils/URLUtils";
import * as BackgroundSharedState from "~/background/BackgroundSharedState";
import {DownloadRequestExtraInfo} from "~/interfaces/DownloadRequestExtraInfo";

// Allow for HTTP and native messaging fallback, without leaving the browser paused indefinitely.
const CAPTURE_TIMEOUT_MS = 20_000

type TabInfo = {
    title?: string,
    url?: string,
}

export type InterceptedBrowserRequestWithResponse = {
    initialRequest: WebRequest.OnSendHeadersDetailsType
    finalRequest: WebRequest.OnSendHeadersDetailsType,
    finalResponse?: WebRequest.OnHeadersReceivedDetailsType,
    capture?: Promise<boolean>
    claimed?: boolean
}

export abstract class DownloadLinkInterceptor {
    protected readonly pendingRequests: Record<string, InterceptedBrowserRequestWithResponse> = {}
    private onMediaDetectedListener: OnMediaInterceptedFromRequestListener | null = null
    private tabCache: Record<number, TabInfo> = {}

    protected setPendingRequest(id: string, requestHeaders: WebRequest.OnSendHeadersDetailsType) {
        let request = this.pendingRequests[id]
        if (request) {
            // track redirects
            request.finalRequest = requestHeaders
        } else {
            this.pendingRequests[id] = {
                initialRequest: requestHeaders,
                finalRequest: requestHeaders,
            }
        }
    }

    removePendingRequest(id: string) {
        setTimeout(() => {
            delete this.pendingRequests[id]
        }, 20_000)
    }

    protected readonly newTabs: Record<number, string> = {}

    protected addItemToNewTabs(tabId: number, link: string) {
        this.newTabs[tabId] = link
    }

    protected removeItemInNewTabs(tabId: number) {
        delete this.newTabs[tabId]
    }

    //utils

    protected isInConfigBlacklist(url: string) {
        const blackList = Configs.getLatestConfig().blacklistedUrls
        if (blackList.length == 0) {
            return false
        }
        return urlMatch(url, blackList)
    }

    protected isWebPageComponents(responseHeaders: Headers) {
        const contentType = getContentType(responseHeaders)
        if (contentType?.toLowerCase().startsWith("text/")) {
            return true
        }
        return false
    }

    protected isHLSRequest(
        url: string,
        requestHeaders: Headers,
        responseHeaders: Headers,
    ): InterceptedMediaResult | false {
        // checkForHLS only lets playlists through
        return {
            type: "media",
            mediaType: "hls",
            url: url,
            requestHeaders: requestHeaders,
            responseHeaders: responseHeaders,
        }
    }

    protected isDirectMedia(
        url: string,
        requestHeaders: Headers,
        responseHeaders: Headers,
    ): InterceptedMediaResult | false {
        // playlists are handled by checkForHLS
        if (!isPlayableFile(responseHeaders.get("content-type"))) {
            return false
        }
        return {
            type: "media",
            mediaType: "http",
            url: url,
            requestHeaders: requestHeaders,
            responseHeaders: responseHeaders,
        }
    }

    protected isInRegisteredFileFormats(fileExtension: string) {
        const extension = fileExtension.toLowerCase()
        if (!Configs.getLatestConfig().registeredFileTypes.includes(extension)) {
            return false
        }
        return true
    }

    private doWeAcceptThisFileSize(contentLength: number | null): boolean {
        if (contentLength === null) {
            // no Content-Length header, accept it
            return true
        }
        const minKb = Configs.getLatestConfig().captureFileSizeMinimumKb || 0
        if (minKb > 0) {
            // skip files smaller than the minimum size
            if (contentLength < minKb * 1024) {
                return false
            }
        }
        return true
    }

    private getDownloadSize(
        details: Downloads.DownloadItem,
        response: WebRequest.OnHeadersReceivedDetailsType | undefined,
    ): number | null {
        // Firefox gives -1 for every unfinished download, and Chrome 0 when the size is unknown
        return getContentLength(getHeaders(response?.responseHeaders))
            ?? [details.fileSize, details.totalBytes].find(size => size > 0)
            ?? null
    }

    protected shouldHandleRequestForDirectDownload(details: WebRequest.OnHeadersReceivedDetailsType): boolean {
        if (!(
            details.type === "main_frame"
            || details.type === "sub_frame"
        )) {
            return false
        }
        if (details.method !== "GET") {
            // we only handle GET method
            return false
        }
        if (!Configs.getLatestConfig().autoCaptureLinks) {
            return false
        }
        if (!inRange(details.statusCode, 200, 299)) {
            return false
        }
        const responseHeaders = getHeaders(details.responseHeaders)
        if (this.isWebPageComponents(responseHeaders)) {
            return false
        }
        if (this.isInConfigBlacklist(details.originUrl || details.url)) {
            return false
        }
        const downloadPage = this.getDownloadPage(details)
        if (downloadPage && this.isInConfigBlacklist(downloadPage)) {
            return false
        }
        // check file size minimum requirement
        const contentLength = getContentLength(responseHeaders)
        if (!this.doWeAcceptThisFileSize(contentLength)) {
            return false
        }

        if (this.isBypassShortcutPressed()) {
            return false
        }

        return this.isDirectDownloadContent(details, responseHeaders)
    }

    private isBypassShortcutPressed() {
        return BackgroundSharedState.isBypassShortcutPressed()
    }

    private isDirectDownloadContent(
        details: WebRequest.OnHeadersReceivedDetailsType,
        responseHeaders: Headers,
    ): boolean {
        let fileName = getFileFromHeaders(responseHeaders)
        if (fileName === null) {
            fileName = getFileFromUrl(details.url)
        }
        if (fileName == null) {
            return false
        }
        const ext = getFileExtension(fileName)
        if (!this.isInRegisteredFileFormats(ext)) {
            return false
        }
        return true
    }


    private async requestAddDownload(item: DownloadRequestItem, extraInfo: DownloadRequestExtraInfo): Promise<boolean> {
        const fallback = getLatestConfig().allowPassDownloadIfAppNotRespond
        // Only show a modal error when the browser cannot take over.
        const send = fallback ? sendToApp : addDownload
        let timer: ReturnType<typeof setTimeout> | undefined
        try {
            const timeout = new Promise<boolean>(resolve => {
                timer = setTimeout(() => resolve(false), CAPTURE_TIMEOUT_MS)
            })
            const accepted = await Promise.race([send([item], extraInfo), timeout])
            return accepted || !fallback
        } catch {
            return !fallback
        } finally {
            clearTimeout(timer)
        }
    }

    private isExcluded(request: InterceptedBrowserRequestWithResponse) {
        return isYouTubeUrl(request.initialRequest.url) || isYouTubeUrl(request.finalRequest.url) ||
            isYouTubeUrl(request.finalRequest.originUrl) || isYouTubeUrl(this.getDownloadPage(request.finalRequest))
    }

    protected createDirectDownloadItemFromWebRequest(
        request: WebRequest.OnSendHeadersDetailsType,
    ): DownloadRequestItem {
        let headers: Record<string, string> | null = null
        if (request?.requestHeaders) {
            headers = {}
            request.requestHeaders.forEach((header) => {
                if (header.value) {
                    headers![header.name] = header.value
                }
            })
        }
        const documentUrl = this.getDownloadPage(request)
        return {
            link: request.url,
            headers: headers,
            downloadPage: documentUrl,
            description: null,
            type: "http",
            suggestedName: null,
        }
    }

    private getDownloadPage(request: WebRequest.OnSendHeadersDetailsType): string | null {
        let documentUrl = request.documentUrl
        if (documentUrl) {
            return documentUrl
        }
        try {
            const tab = this.tabCache[request.tabId]
            return tab.url ?? null
        } catch (error) {
            return null
        }
    }

    protected isItNewTab(tabId: number) {
        const link = this.newTabs[tabId]
        return link !== undefined
    }


    protected async closeIfItWasNewTab(request: WebRequest.OnSendHeadersDetailsType) {
        if (!getLatestConfig().closeNewTabIfItWasCaptured) {
            return
        }
        const tabId = request.tabId
        if (this.isItNewTab(tabId)) {
            await browser.tabs.remove(tabId)
        }
    }

    // end of helper functions

    redirectDownloadsToExtension() {
        const filter: WebRequest.RequestFilter = {
            urls: ["*://*/*"],
        }
        browser.tabs.onCreated.addListener((tab) => {
            if (tab.id && tab.url) {
                this.addItemToNewTabs(tab.id, tab.url)
            }
            this.updateTabCache(tab)
        })
        browser.tabs.onUpdated.addListener((tabId, changeInfo, tab) => {
            if (changeInfo.url) {
                this.removeItemInNewTabs(tabId)
            }
            this.updateTabCache(tab)
        })
        browser.tabs.onRemoved.addListener((tabId, _) => {
            this.removeItemInNewTabs(tabId)
            delete this.tabCache[tabId]
        })
        browser.webRequest.onSendHeaders.addListener(
            (details) => {
                this.setPendingRequest(details.requestId, details)
            },
            filter,
            run(() => {
                const extra: WebRequest.OnSendHeadersOptions[] = ["requestHeaders"]
                if (isChrome()) {
                    // chrome does not give us all headers unless we ask it
                    extra.push("extraHeaders")
                }
                return extra
            })
        )
        browser.webRequest.onErrorOccurred.addListener(
            (details) => {
                this.removePendingRequest(details.requestId)
            },
            filter,
        )
        browser.webRequest.onResponseStarted.addListener(
            (details) => {
                const request = this.pendingRequests[details.requestId]
                if (!request) {
                    return
                }
                this.checkForDirectMedia(details, request.finalRequest)
            },
            {
                types: ["media"],
                urls: ["*://*/*"],
            },
            [
                "responseHeaders"
            ],
        )
        browser.webRequest.onResponseStarted.addListener(
            (details) => {
                const request = this.pendingRequests[details.requestId]
                if (!request) {
                    return
                }
                this.checkForHLS(details, request.finalRequest)
            }, {
                // "media" is for browsers that can play HLS without the help of the page
                types: ["xmlhttprequest", "media"],
                // the address does not always say that it is a playlist: checkForHLS decides
                urls: ["*://*/*"],
            },
            [
                "responseHeaders"
            ]
        )
        browser.webRequest.onCompleted.addListener(
            (details) => {
                this.removePendingRequest(details.requestId)
            },
            filter
        )
        browser.webRequest.onHeadersReceived.addListener(
            async (details) => {
                const request = this.pendingRequests[details.requestId]
                if (!request) return this.passResponse()
                request.finalResponse = details
                if (!this.shouldHandleRequestForDirectDownload(details) || this.isExcluded(request)) {
                    return this.passResponse()
                }
                // Chrome can create the browser download before the app replies. Both events
                // must use the same decision, including when the app has already refused.
                request.capture ??= this.requestAddDownload(
                    this.createDirectDownloadItemFromWebRequest(request.finalRequest),
                    {tabId: request.initialRequest.tabId},
                )
                if (!await request.capture) return this.passResponse()
                await this.closeIfItWasNewTab(request.finalRequest)
                return this.cancelResponse()
            },
            filter,
            run(() => {
                const extra: WebRequest.OnHeadersReceivedOptions[] = ["responseHeaders"]
                if (this.canBlockResponse()) {
                    extra.push("blocking")
                }
                return extra
            })
        )
        browser.downloads?.onCreated?.addListener(async (details) => {
            if (!getLatestConfig().autoCaptureLinks) {
                return
            }
            // filter blob:, data: etc.
            if (!details.url.startsWith("http")) {
                return
            }
            if (details.byExtensionId) {
                return
            }
            const diffTime = DateUtils.diffTime(details.startTime, Date.now())
            if (diffTime !== null && diffTime > 10_000) {
                return
            }
            if (details.endTime) {
                return
            }
            // Ignore browser retries without a new web request. A previous decision for
            // the same URL must never cancel a later download.
            const request = Object.values(this.pendingRequests).reverse().find(candidate =>
                !candidate.claimed && (candidate.finalRequest.url === details.url || candidate.initialRequest.url === details.url))
            if (!request) return
            request.claimed = true
            // Firefox waits for the decision before it creates the download, and an accepted one
            // never gets here: this one was refused and must be left alone.
            if (request.capture && this.canBlockResponse()) return
            if (this.isExcluded(request) || isYouTubeUrl(details.referrer)) return

            if (!request.capture) {
                const {finalRequest, finalResponse} = request
                const downloadPage = this.getDownloadPage(finalRequest) || details.referrer || null
                if (finalRequest.method !== "GET" || this.isInConfigBlacklist(finalRequest.url) ||
                    (downloadPage && this.isInConfigBlacklist(downloadPage)) ||
                    !this.doWeAcceptThisFileSize(this.getDownloadSize(details, finalResponse)) || this.isBypassShortcutPressed()) {
                    return
                }
                if (finalResponse && (this.isInConfigBlacklist(finalResponse.originUrl || finalResponse.url) ||
                    !this.isDirectDownloadContent(finalResponse, getHeaders(finalResponse.responseHeaders)))) {
                    return
                }
                request.capture = this.captureBrowserDownload(request, downloadPage)
            }
            await this.finishBrowserDownload(details.id, details.paused, request.capture)
        })
    }

    private async captureBrowserDownload(request: InterceptedBrowserRequestWithResponse, page: string | null) {
        const item = this.createDirectDownloadItemFromWebRequest(request.finalRequest)
        item.downloadPage = page
        if (getLatestConfig().sendHeaders && (!item.headers || Object.keys(item.headers).length === 0)) {
            item.headers = await getHeadersForUrl(item.link, request.initialRequest.tabId)
        }
        return this.requestAddDownload(item, {tabId: request.initialRequest.tabId})
    }

    private async finishBrowserDownload(id: number, alreadyPaused: boolean, capture: Promise<boolean>) {
        // Chrome keeps the original request (including one-use URLs) alive while Datload decides.
        // Firefox cancels the request of a paused download and may be unable to resume it,
        // so there the browser goes on until Datload accepts.
        // Only resume downloads that we paused ourselves.
        const paused = !alreadyPaused && !this.canBlockResponse() && await browser.downloads.pause(id).then(() => true, () => false)
        try {
            if (await capture) {
                await browser.downloads.cancel(id)
                await browser.downloads.erase({id}).catch(() => undefined)
                return
            }
        } catch (error) {
            console.warn("Could not take over browser download", error)
        }
        if (paused) {
            await browser.downloads.resume(id).catch(error => console.warn("Cannot resume download", error))
        }
    }

    onMediaDetected(tabId: number, frameId: number, mediaResult: InterceptedMediaResult) {
        this.onMediaDetectedListener?.onMediaDetected(
            tabId, frameId, mediaResult,
        )
    }

    abstract passResponse(): any

    abstract cancelResponse(): any

    abstract canBlockResponse(): boolean

    setOnMediaDetectedListener(
        onMediaDetectedListener: OnMediaInterceptedFromRequestListener | null
    ) {
        this.onMediaDetectedListener = onMediaDetectedListener
    }

    private checkForHLS(details: WebRequest.OnResponseStartedDetailsType, request: WebRequest.OnSendHeadersDetailsType) {
        // first, because it is called for every request of every page
        const contentType = details.responseHeaders?.find(({name}) => name.toLowerCase() === "content-type")?.value
        if (!isPlaylist(details.url, contentType ?? null) || !this.shouldProcessMedia(details)) {
            return
        }
        const isHLS = this.isHLSRequest(
            details.url,
            getHeaders(request.requestHeaders),
            getHeaders(details.responseHeaders),
        );
        if (isHLS) {
            this.onMediaDetected(
                details.tabId,
                details.frameId,
                isHLS,
            )
        }
    }

    private shouldProcessMedia(details: WebRequest.OnResponseStartedDetailsType | WebRequest.OnCompletedDetailsType) {
        if (!Configs.getLatestConfig().videoButtonEnabled || !hasDownloadableAnswer(details)) {
            return false
        }
        const resourceUrl = details.originUrl || details.url;
        if (this.isInConfigBlacklist(resourceUrl)) {
            return false
        }
        if (isYouTubeUrl(details.url) || isYouTubeUrl(resourceUrl)) {
            return false
        }
        const downloadPage = this.getDownloadPage(details)
        if (downloadPage) {
            if (this.isInConfigBlacklist(downloadPage)) {
                return false
            }
            if (isYouTubeUrl(downloadPage)) {
                return false
            }
        }
        return true
    }

    private checkForDirectMedia(details: WebRequest.OnResponseStartedDetailsType, request: WebRequest.OnSendHeadersDetailsType) {
        if (!this.shouldProcessMedia(details)) {
            return
        }
        // not checked for streams: their playlist is always a small file
        const size = getTotalSize(getHeaders(details.responseHeaders)) ?? null
        if (!this.doWeAcceptThisFileSize(size)) {
            return
        }
        const isMedia = this.isDirectMedia(
            details.url,
            getHeaders(request.requestHeaders),
            getHeaders(details.responseHeaders),
        );
        if (isMedia) {
            this.onMediaDetected(
                details.tabId,
                details.frameId,
                isMedia,
            )
        }
    }

    private updateTabCache(tab: Tabs.Tab) {
        if (!tab.id) return
        let tabInfo = this.tabCache[tab.id]
        if (!tabInfo) {
            tabInfo = {}
            this.tabCache[tab.id] = tabInfo
        }
        tabInfo.url = tab.url
        tabInfo.title = tab.title
    }
}

function getHeaders(responseHeaders?: browser.WebRequest.HttpHeaders): Headers {
    const headers = new Headers()
    responseHeaders?.forEach((header) => {
        if (header.value) {
            // Headers refuses these characters, which Chrome gives for file names sent in UTF-8
            headers.set(header.name, header.value.replace(/[^\x00-\xff]/gu, encodeURIComponent))
        }
    })
    return headers
}
