import HLS from "hls-parser"
import {MasterPlaylist, MediaPlaylist} from "hls-parser/types";
import {DownloadRequestHeaders} from "~/interfaces/DownloadRequestItem";
import {InterceptedMediaResult, InterceptedMediaType} from "~/linkgrabber/LinkGrabberResponse";
import * as HLSUtils from "~/media/HLSUtils";
import {getVideoVariants, VariantInfo} from "~/media/HLSVariants";
import {forwardHeaders, getTotalSize, toDownloadHeaders} from "~/media/MediaHeaders";
import {getFileExtension, getFileFromUrl} from "~/utils/URLUtils";

export interface DetectedMedia {
    id: string
    type: InterceptedMediaType
    url: string
    sourceUrls: string[]
    /** frames that requested it, UNKNOWN_FRAME for requests made by a worker */
    frameIds: number[]
    detectedAt: number
    requestHeaders: DownloadRequestHeaders
    isSilent: boolean
    durationSeconds?: number
    height?: number
    bandwidth?: number
    frameRate?: number
    sizeBytes?: number
}

/** @param withCookies whether the page sent cookies to this address */
export type LoadPlaylist = (url: string, frameId: number, withCookies: boolean) => Promise<string | null>

interface PageMedia {
    media: readonly DetectedMedia[]
    /** when each address was requested for the last time */
    seenUrls: ReadonlyMap<string, number>
    variants: ReadonlyMap<string, VariantInfo>
}

const UNKNOWN_FRAME = -1
// for each type, so that the pieces loaded by a player cannot push its stream out
const MAX_MEDIA = 50
// the only segments the app can join into one file
const SUPPORTED_SEGMENT_EXTENSION = "ts"
// browsers keep a few pages ready for the back button, and their players do not load the playlist again
const MAX_PREVIOUS_PAGES = 5
const EMPTY_PAGE: PageMedia = {media: [], seenUrls: new Map(), variants: new Map()}

/** Remembers the videos a tab requested, so that the button on a video knows what to download. */
export class MediaOnTab {
    private page = EMPTY_PAGE
    private pageStartedAt = 0
    private previousPages: ReadonlyMap<number, PageMedia> = new Map()
    private isClosed = false

    constructor(
        private readonly loadPlaylist: LoadPlaylist,
        private readonly onChanged: () => void,
    ) {
    }

    close(): void {
        this.isClosed = true
        this.page = EMPTY_PAGE
        this.previousPages = new Map()
    }

    /**
     * Called by the page displayed in the tab, with the time it was opened.
     * An older time than before means that the user went back to a page the browser had kept.
     */
    startDocument(startedAt: number): void {
        if (startedAt === this.pageStartedAt || this.isClosed) {
            return
        }
        const known = this.previousPages.get(startedAt)
        const isNewPage = known === undefined && startedAt > this.pageStartedAt
        // the first requests of a new page arrive before the page announces itself
        const left = isNewPage ? selectPeriod(this.page, seenAt => seenAt < startedAt) : this.page
        const next = isNewPage ? selectPeriod(this.page, seenAt => seenAt >= startedAt) : known ?? EMPTY_PAGE
        this.previousPages = new Map(
            [...this.previousPages, [this.pageStartedAt, left] as const]
                .filter(([pageStartedAt]) => pageStartedAt !== startedAt)
                .slice(-MAX_PREVIOUS_PAGES)
        )
        this.page = next
        this.pageStartedAt = startedAt
    }

    getMediaForFrame(frameId: number): DetectedMedia[] {
        return this.page.media.filter(({frameIds}) => frameIds.includes(frameId) || frameIds.includes(UNKNOWN_FRAME))
    }

    findById(id: string): DetectedMedia | undefined {
        return this.page.media.find(media => media.id === id)
    }

    findByUrl(url: string): DetectedMedia | undefined {
        return this.page.media.find(media => media.url === url)
    }

    async process(result: InterceptedMediaResult, frameId: number): Promise<void> {
        // a quality can be known from its master playlist before the player asks for it
        const isKnown = this.page.seenUrls.has(result.url) || this.findByUrl(result.url) !== undefined
        this.markAsSeen(result.url)
        if (isKnown) {
            this.markAsRequestedAgain(result.url, toDownloadHeaders(result.requestHeaders), frameId)
            return
        }
        if (result.mediaType === "hls") {
            await this.processStream(result.url, result.requestHeaders, frameId)
            return
        }
        this.add({
            ...createMedia("http", result.url, frameId, result.requestHeaders),
            sizeBytes: getTotalSize(result.responseHeaders),
        })
    }

    private async processStream(url: string, headers: Headers, frameId: number): Promise<void> {
        const content = await this.loadPlaylist(url, frameId, headers.has("cookie"))
        if (content === null) {
            this.forgetUrl(url)
            return
        }
        const playlist = parsePlaylist(content)
        if (playlist?.isMasterPlaylist) {
            await this.processMaster(playlist, url, headers, frameId)
        } else if (playlist) {
            this.addStream(playlist, url, headers, frameId)
        }
    }

    private addStream(playlist: MediaPlaylist, url: string, headers: Headers, frameId: number): void {
        if (isSupported(playlist, url)) {
            this.add({
                ...createMedia("hls", url, frameId, headers),
                durationSeconds: playlist.segments.reduce((total, segment) => total + segment.duration, 0),
            })
        }
    }

    private async processMaster(
        playlist: MasterPlaylist, url: string, headers: Headers, frameId: number,
    ): Promise<void> {
        if (this.isClosed) {
            return
        }
        const variants = getVideoVariants(playlist, url, HLSUtils.isPlayListEncrypted(playlist))
        const known = new Map([...this.page.variants, ...variants.map(info => [info.url, info] as const)])
        this.page = {...this.page, variants: known}
        this.replaceMedia(this.page.media.map(media => this.withVariantInfo(media)))
        await Promise.all(variants
            .filter(info => !info.isEncrypted && !this.page.seenUrls.has(info.url))
            .map(info => this.processVariant(info.url, forwardHeaders(headers, url, info.url), frameId)))
    }

    private async processVariant(url: string, headers: Headers, frameId: number): Promise<void> {
        const content = await this.loadPlaylist(url, frameId, headers.has("cookie"))
        const playlist = content === null ? null : parsePlaylist(content)
        // the player may have asked for it in the meantime, and its own headers are the right ones
        const isKnown = this.findByUrl(url) !== undefined
        // a quality never is a list of qualities: following it would let a page start endless requests
        if (playlist && !playlist.isMasterPlaylist && !isKnown) {
            this.addStream(playlist, url, headers, frameId)
        }
    }

    private withVariantInfo(media: DetectedMedia): DetectedMedia {
        const info = this.page.variants.get(media.url)
        if (!info) {
            return media
        }
        const {masterUrl, height, bandwidth, frameRate, isSilent} = info
        return {
            ...media, height, bandwidth, frameRate, isSilent,
            sourceUrls: [...new Set([...media.sourceUrls, masterUrl])],
        }
    }

    private add(media: DetectedMedia): void {
        const known = this.findByUrl(media.url)
        const others = this.page.media.filter(({url}) => url !== media.url)
        this.replaceMedia([...others, this.withVariantInfo({...media, id: known?.id ?? media.id})])
    }

    private markAsSeen(url: string): void {
        this.page = {...this.page, seenUrls: new Map([...this.page.seenUrls, [url, Date.now()]])}
    }

    /** The server may answer the next time the player asks. */
    private forgetUrl(url: string): void {
        this.page = {...this.page, seenUrls: new Map([...this.page.seenUrls].filter(([seenUrl]) => seenUrl !== url))}
    }

    private markAsRequestedAgain(url: string, requestHeaders: DownloadRequestHeaders, frameId: number): void {
        // a player reads a file in many parts: only the first request of each frame is worth telling
        const hasNews = this.page.media.some(({sourceUrls, type, frameIds}) =>
            sourceUrls.includes(url) && (type === "hls" || !frameIds.includes(frameId)))
        const media = this.page.media.map(media => media.sourceUrls.includes(url)
            ? {
                ...media,
                requestHeaders: media.url === url ? requestHeaders : media.requestHeaders,
                detectedAt: Date.now(),
                frameIds: [...new Set([...media.frameIds, frameId])],
            }
            : media
        )
        this.page = {...this.page, media}
        if (hasNews) {
            this.onChanged()
        }
    }

    private replaceMedia(media: readonly DetectedMedia[]): void {
        if (this.isClosed) {
            return
        }
        const usable = media.filter(({url}) => !this.page.variants.get(url)?.isEncrypted)
        this.page = {...this.page, media: [...getLatest(usable, "hls"), ...getLatest(usable, "http")]}
        this.onChanged()
    }
}

function selectPeriod({media, seenUrls, variants}: PageMedia, isInPeriod: (time: number) => boolean): PageMedia {
    const selectedUrls = new Map([...seenUrls].filter(([, seenAt]) => isInPeriod(seenAt)))
    return {
        media: media.filter(({detectedAt}) => isInPeriod(detectedAt)),
        seenUrls: selectedUrls,
        variants: new Map([...variants].filter(([, {masterUrl}]) => selectedUrls.has(masterUrl))),
    }
}

function getLatest(media: readonly DetectedMedia[], wantedType: InterceptedMediaType): DetectedMedia[] {
    return media.filter(({type}) => type === wantedType).slice(-MAX_MEDIA)
}

function createMedia(
    type: InterceptedMediaType, url: string, frameId: number, headers: Headers,
): DetectedMedia {
    return {
        id: crypto.randomUUID(),
        type,
        url,
        sourceUrls: [url],
        frameIds: [frameId],
        detectedAt: Date.now(),
        requestHeaders: toDownloadHeaders(headers),
        isSilent: false,
    }
}

function parsePlaylist(content: string): MasterPlaylist | MediaPlaylist | null {
    try {
        return HLS.parse(content)
    } catch {
        // not a playlist, or one that breaks the standard: the app could not read it either
        return null
    }
}

function isSupported(playlist: MediaPlaylist, url: string): boolean {
    const [firstSegment] = playlist.segments
    const isComplete = playlist.endlist || playlist.playlistType === "VOD"
    if (!firstSegment || !isComplete || HLSUtils.isMediaPlayListEncrypted(playlist)) {
        return false
    }
    const segmentUrl = URL.canParse(firstSegment.uri, url) ? new URL(firstSegment.uri, url).href : ""
    const fileName = getFileFromUrl(segmentUrl)
    return fileName !== null && getFileExtension(fileName).toLowerCase() === SUPPORTED_SEGMENT_EXTENSION
}
