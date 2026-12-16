/** Messages between the video button (content script, one per frame) and the background. */
export const OverlayMessages = Object.freeze({
    GET_STATE: "datload/overlay/get-state",
    DOWNLOAD: "datload/overlay/download",
    STATE_CHANGED: "datload/overlay/state-changed",
    LOAD_PLAYLIST: "datload/overlay/load-playlist",
} as const)

/** Why the app cannot download a stream that was found. */
export type StreamProblem = "protected" | "live" | "format"

/** What the page side needs to know about a media. Cookies and other headers never leave the background. */
export interface OverlayMedia {
    id: string
    type: "hls" | "http"
    /** every address the player may use for this media: the file or stream itself, and its master playlist */
    sourceUrls: string[]
    durationSeconds?: number
    height?: number
    bandwidth?: number
    size?: string
    /** last time the page requested it, in milliseconds since the epoch */
    detectedAt: number
    /** the sound is in another stream that Datload does not download */
    isSilent: boolean
    /** undefined when Datload can download it */
    unavailable?: StreamProblem
}

export interface OverlayState {
    enabled: boolean
    media: OverlayMedia[]
}

export type DownloadTarget =
    | { kind: "direct", url: string }
    | { kind: "media", id: string }

export interface GetStateRequest {
    type: typeof OverlayMessages.GET_STATE
    documentStartedAt: number
}

export interface DownloadRequest {
    type: typeof OverlayMessages.DOWNLOAD
    target: DownloadTarget
}

/** Tells every frame of a tab to ask for its state again. */
export interface StateChangedMessage {
    type: typeof OverlayMessages.STATE_CHANGED
}

export interface LoadPlaylistRequest {
    type: typeof OverlayMessages.LOAD_PLAYLIST
    url: string
    withCookies: boolean
}

export type DownloadError = "unreachable" | "rejected" | "gone" | "reload"
export type DownloadResult = { ok: true } | { ok: false, error: DownloadError }
