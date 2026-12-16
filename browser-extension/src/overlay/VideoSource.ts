import {DownloadTarget, OverlayMedia, StreamProblem} from "~/overlay/OverlayProtocol";
import {formatBandwidth} from "~/utils/UnitFormat";

/** Plays an object that a worker of the page fills: it has no address, but it works like a "blob:" one. */
export const WORKER_SOURCE = "blob:worker"

export interface VideoSnapshot {
    /** empty when there is nothing to play yet, or when the video shows a camera */
    src: string
    duration: number
    /** the video uses a copy protection (DRM) */
    isProtected: boolean
    /** the video shows a camera, a shared screen or a call: there is no file behind it */
    isCamera: boolean
    /** when this source was first seen on the video, in milliseconds since the epoch */
    sourceStartedAt: number
}

/** Why a video has no download option. */
export type UnavailableReason = StreamProblem | "notFound" | "notStarted"

export interface DownloadOption {
    target: DownloadTarget
    height?: number
    kind: "file" | "stream"
    title: string | null
    details: string[]
    isSilent: boolean
}

const MIN_DURATION_TOLERANCE_SECONDS = 2
const DURATION_TOLERANCE_RATIO = 0.01
// the length of a playlist and the one of its video differ a little because of rounding
const DURATION_NOISE_SECONDS = 0.5
// players usually load the playlist a little before they attach it to the video
const PLAYLIST_LEAD_TIME_MS = 10_000

/** Lists what can be downloaded for a video, best quality first. */
export function getDownloadOptions(video: VideoSnapshot, media: readonly OverlayMedia[]): DownloadOption[] {
    if (video.isProtected) {
        return []
    }
    if (isWebUrl(video.src)) {
        return getOptionsForWebSource(video, media)
    }
    if (video.src.startsWith("blob:")) {
        return toStreamOptions(selectStreamsOf(video, media.filter(isStream).filter(isAvailable)))
    }
    return []
}

/** Only for a video without download option. Null means: not a video one could download, so no button. */
export function getUnavailableReason(video: VideoSnapshot, media: readonly OverlayMedia[]): UnavailableReason | null {
    if (video.isCamera) {
        return null
    }
    if (video.isProtected) {
        return "protected"
    }
    if (video.src === "") {
        return "notStarted"
    }
    const impossible = media.filter(isStream).filter(stream => !isAvailable(stream))
    const stream = isWebUrl(video.src)
        ? impossible.find(({sourceUrls}) => sourceUrls.includes(video.src))
        : findImpossibleStream(video, impossible)
    return stream?.unavailable ?? (video.duration === Infinity ? "live" : "notFound")
}

function findImpossibleStream(video: VideoSnapshot, streams: OverlayMedia[]): OverlayMedia | undefined {
    const withLength = streams.filter(({durationSeconds}) => durationSeconds !== undefined)
    const [sameLength] = video.duration === Infinity ? [] : selectStreamsOf(video, withLength)
    // lives and protected lists of qualities have no length: the time they were loaded is the only clue
    const [recent] = selectRecent(video, streams.filter(({durationSeconds}) => durationSeconds === undefined))
    return sameLength ?? recent
}

function getOptionsForWebSource(video: VideoSnapshot, media: readonly OverlayMedia[]): DownloadOption[] {
    const known = media.filter(item => item.sourceUrls.includes(video.src))
    const streams = known.filter(isStream).filter(isAvailable)
    if (streams.length > 0) {
        return toStreamOptions(streams)
    }
    if (isPlaylistUrl(video.src) || known.some(isStream)) {
        // the background looked at this playlist and Datload cannot download it
        return []
    }
    return [{
        target: {kind: "direct", url: video.src},
        kind: "file",
        title: null,
        details: compact([known[0]?.size, formatDuration(video.duration)]),
        isSilent: false,
    }]
}

/** A page can hold several players: keep only the streams that can belong to this video. */
function selectStreamsOf(video: VideoSnapshot, streams: OverlayMedia[]): OverlayMedia[] {
    if (Number.isFinite(video.duration) && video.duration > 0) {
        return keepOneVideo(video, streams.filter(stream => hasSameDuration(video.duration, stream.durationSeconds)))
    }
    return selectRecent(video, streams)
}

function selectRecent(video: VideoSnapshot, streams: OverlayMedia[]): OverlayMedia[] {
    const recent = streams.filter(stream => stream.detectedAt >= video.sourceStartedAt - PLAYLIST_LEAD_TIME_MS)
    return recent.length > 0 ? recent : streams
}

/** Videos of a feed often last almost the same time: keep the closest one, with all its qualities. */
function keepOneVideo(video: VideoSnapshot, streams: OverlayMedia[]): OverlayMedia[] {
    const durationGap = (stream: OverlayMedia): number => Math.abs((stream.durationSeconds ?? 0) - video.duration)
    const timeGap = (stream: OverlayMedia): number => Math.abs(stream.detectedAt - video.sourceStartedAt)
    const smallestGap = Math.min(...streams.map(durationGap))
    const [best] = streams
        .filter(stream => durationGap(stream) - smallestGap <= DURATION_NOISE_SECONDS)
        .sort((a, b) => timeGap(a) - timeGap(b))
    return streams.filter(({sourceUrls}) => sourceUrls.some(url => best.sourceUrls.includes(url)))
}

function hasSameDuration(duration: number, streamDuration: number | undefined): boolean {
    if (streamDuration === undefined) {
        return false
    }
    const tolerance = Math.max(MIN_DURATION_TOLERANCE_SECONDS, duration * DURATION_TOLERANCE_RATIO)
    return Math.abs(duration - streamDuration) <= tolerance
}

function toStreamOptions(streams: readonly OverlayMedia[]): DownloadOption[] {
    return [...streams]
        .sort((a, b) => (b.height ?? 0) - (a.height ?? 0) || (b.bandwidth ?? 0) - (a.bandwidth ?? 0))
        .map(stream => ({
            target: {kind: "media", id: stream.id},
            kind: "stream",
            title: stream.height ? `${stream.height}p` : null,
            details: compact([
                stream.bandwidth ? formatBandwidth(stream.bandwidth) : undefined, formatDuration(stream.durationSeconds),
            ]),
            isSilent: stream.isSilent,
        }))
}

function isStream(media: OverlayMedia): boolean {
    return media.type === "hls"
}

function isAvailable(media: OverlayMedia): boolean {
    return media.unavailable === undefined
}

function isWebUrl(url: string): boolean {
    return /^https?:\/\//i.test(url)
}

function isPlaylistUrl(url: string): boolean {
    return URL.canParse(url) && /\.(m3u8|mpd)$/i.test(new URL(url).pathname)
}

export function formatDuration(duration: number | undefined): string | undefined {
    if (duration === undefined || !Number.isFinite(duration) || duration <= 0) {
        return undefined
    }
    const total = Math.round(duration)
    const pad = (value: number): string => value.toString().padStart(2, "0")
    const hours = Math.floor(total / 3600)
    const minutesAndSeconds = `${pad(Math.floor(total / 60) % 60)}:${pad(total % 60)}`
    return hours > 0 ? `${hours}:${minutesAndSeconds}` : minutesAndSeconds
}

function compact(values: (string | undefined)[]): string[] {
    return values.filter((value): value is string => value !== undefined)
}
