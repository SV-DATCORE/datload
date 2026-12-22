import browser from "webextension-polyfill";
import {LoadPlaylistRequest, OverlayMessages} from "~/overlay/OverlayProtocol";
import {isYouTubeUrl} from "~/media/MediaBlackList";
import {getSeparateCookieStore} from "~/utils/CookieStore";

// this file is also loaded by every page: keep hls-parser and other libraries out of it
const MAX_HLS_PLAYLIST_SIZE = 2 * 1024 * 1024
const PLAYLIST_HEADER = "#EXTM3U"
const LOADING_TIMEOUT_MS = 10_000
// a player that starts on its own can ask for its playlist before the script of the extension runs in the page
const PAGE_RETRY_DELAY_MS = 250
const PAGE_RETRY_COUNT = 24

/**
 * Only exists in the pages of Firefox. There, a script of the extension sends its requests in its own name, and many
 * video servers refuse them: this one sends them as the page does.
 * In the other browsers, this name can be a frame of the page: never read it there.
 */
declare const content: { fetch: typeof fetch }

/**
 * Used by the background and by the page side. Returns null for anything that is not a small HLS playlist.
 * @param withCookies only when the page itself sent cookies to this address
 */
export async function fetchPlaylistText(
    url: string, withCookies: boolean, request: typeof fetch = fetch,
): Promise<string | null> {
    if (!/^https?:\/\//i.test(url) || isYouTubeUrl(url)) {
        return null
    }
    try {
        const response = await request(url, {
            credentials: withCookies ? "include" : "omit",
            signal: AbortSignal.timeout(LOADING_TIMEOUT_MS),
        })
        if (!response.ok || Number(response.headers.get("content-length") ?? 0) > MAX_HLS_PLAYLIST_SIZE) {
            return null
        }
        const text = await readText(response, MAX_HLS_PLAYLIST_SIZE)
        return text?.trimStart().startsWith(PLAYLIST_HEADER) ? text : null
    } catch {
        // blocked by the server or offline: the caller tries another way or shows no button
        return null
    }
}

/** Same as fetchPlaylistText, for the page side: the server must see the page of the player, not the extension. */
export async function fetchPlaylistAsPage(url: string, withCookies: boolean): Promise<string | null> {
    const isFirefox = process.env.EXTENSION_TARGET === "firefox"
    const text = isFirefox ? await fetchPlaylistText(url, withCookies, content.fetch) : null
    // the rules of the page can forbid what the extension may do
    return text ?? fetchPlaylistText(url, withCookies)
}

/** Returns null when the answer is too long: servers do not always announce the size. */
async function readText(response: Response, maxBytes: number): Promise<string | null> {
    if (!response.body) {
        return null
    }
    const reader = response.body.getReader()
    const decoder = new TextDecoder()
    let text = ""
    let readBytes = 0
    for (let piece = await reader.read(); !piece.done; piece = await reader.read()) {
        readBytes += piece.value.byteLength
        if (readBytes > maxBytes) {
            await reader.cancel()
            return null
        }
        text += decoder.decode(piece.value, {stream: true})
    }
    return text + decoder.decode()
}

/**
 * Some servers only answer to requests that come from the page of the player,
 * so when they refuse the extension the page side reads the playlist.
 * It is also the only one to read those of private windows and containers.
 */
export async function loadPlaylist(
    tabId: number, url: string, frameId: number, withCookies: boolean,
): Promise<string | null> {
    if (isYouTubeUrl(url)) return null
    // the background would send the cookies of the main profile for a private window or a container
    const isMainProfile = await getSeparateCookieStore(tabId) === undefined
    const text = isMainProfile ? await fetchPlaylistText(url, withCookies) : null
    if (text !== null) {
        return text
    }
    for (let attempt = 0; attempt < PAGE_RETRY_COUNT; attempt++) {
        const answer = await askPage(tabId, {type: OverlayMessages.LOAD_PLAYLIST, url, withCookies}, frameId)
        if (answer !== undefined) {
            return answer
        }
        await new Promise(resolve => setTimeout(resolve, PAGE_RETRY_DELAY_MS))
    }
    return null
}

/** Returns undefined when nobody answers: the page is not ready yet, or it is gone. */
async function askPage(
    tabId: number, request: LoadPlaylistRequest, frameId: number,
): Promise<string | null | undefined> {
    try {
        const answer: unknown = await browser.tabs.sendMessage(tabId, request, {frameId: Math.max(frameId, 0)})
        return typeof answer === "string" || answer === null ? answer : undefined
    } catch {
        return undefined
    }
}
