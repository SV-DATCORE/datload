import {DownloadRequestHeaders} from "~/interfaces/DownloadRequestItem";

// they describe the player's own request (which part of the file, which connection), not the file
const PLAYER_ONLY_HEADERS: ReadonlySet<string> = new Set([
    "range", "if-range", "if-match", "if-none-match", "if-modified-since", "if-unmodified-since",
    "host", "connection", "content-length", "accept-encoding",
])
const CREDENTIAL_HEADERS = ["cookie", "authorization"]

export function toDownloadHeaders(headers: Headers): DownloadRequestHeaders {
    return Object.fromEntries(
        [...headers.entries()].filter(([name]) => !PLAYER_ONLY_HEADERS.has(name.toLowerCase()))
    )
}

/** Headers to reuse for an address found inside a playlist: credentials stay with the server they belong to. */
export function forwardHeaders(headers: Headers, fromUrl: string, toUrl: string): Headers {
    const forwarded = new Headers(headers)
    if (new URL(fromUrl).host !== new URL(toUrl).host) {
        CREDENTIAL_HEADERS.forEach(name => forwarded.delete(name))
    }
    return forwarded
}

/** False for playlists and for the small pieces that stream players load one after the other. */
export function isPlayableFile(contentType: string | null): boolean {
    const type = (contentType ?? "").split(";")[0].trim().toLowerCase()
    return /^(video|audio)\//.test(type) && !/mpegurl|mp2t|iso\.segment/.test(type)
}

/** Many servers give their playlists an address without extension, and some a wrong content type. */
export function isPlaylist(url: string, contentType: string | null): boolean {
    const hasPlaylistName = URL.canParse(url) && /\.m3u8$/i.test(new URL(url).pathname)
    return hasPlaylistName || /mpegurl/i.test(contentType ?? "")
}

export function getTotalSize(responseHeaders: Headers): number | undefined {
    const contentRange = responseHeaders.get("content-range")
    const size = contentRange
        ? contentRange.split("/").pop()
        : responseHeaders.get("content-length")
    return size && /^\d+$/.test(size) ? Number(size) : undefined
}
