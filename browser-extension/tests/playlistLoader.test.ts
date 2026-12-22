import {afterEach, beforeEach, describe, expect, it, vi} from "vitest";
import {fetchPlaylistText, loadPlaylist} from "~/media/PlaylistLoader";
import {OverlayMessages} from "~/overlay/OverlayProtocol";
import {fakeBrowser} from "./fakeBrowser";

const URL_ = "https://cdn.test/a.m3u8"
const PLAYLIST_TYPE = {"Content-Type": "application/vnd.apple.mpegurl"}
const fetchMock = vi.fn<typeof fetch>()

describe("playlist loading", () => {
    beforeEach(() => {
        vi.stubGlobal("fetch", fetchMock)
        fetchMock.mockReset()
        fakeBrowser.tabs.sendMessage.mockReset()
    })
    afterEach(() => {
        vi.useRealTimers()
        vi.unstubAllGlobals()
    })

    it("reads a playlist with the cookies of the site", async () => {
        fetchMock.mockResolvedValue(new Response("#EXTM3U", {headers: PLAYLIST_TYPE}))
        expect(await fetchPlaylistText(URL_, true)).toBe("#EXTM3U")
        expect(fetchMock).toHaveBeenCalledWith(URL_, expect.objectContaining({credentials: "include"}))
    })
    it("does not fetch YouTube variants through the background or the player", async () => {
        const url = "https://video.googlevideo.com/index.m3u8"
        expect(await loadPlaylist(1, url, 0, true)).toBeNull()
        expect(await fetchPlaylistText(url, true)).toBeNull()
        expect(fetchMock).not.toHaveBeenCalled()
        expect(fakeBrowser.tabs.sendMessage).not.toHaveBeenCalled()
    })
    it("sends no cookie when the page did not", async () => {
        fetchMock.mockResolvedValue(new Response("#EXTM3U", {headers: PLAYLIST_TYPE}))
        await fetchPlaylistText(URL_, false)
        expect(fetchMock).toHaveBeenCalledWith(URL_, expect.objectContaining({credentials: "omit"}))
    })
    it("stops reading an endless answer", async () => {
        let sentBytes = 0
        const endless = new ReadableStream<Uint8Array>({
            pull(controller) {
                // not really endless, so that a mistake fails the test instead of filling the memory
                if (sentBytes > 8 * 1024 * 1024) {
                    controller.close()
                    return
                }
                sentBytes += 64 * 1024
                controller.enqueue(new TextEncoder().encode("#EXTM3U".padEnd(64 * 1024, "x")))
            },
        })
        fetchMock.mockResolvedValue(new Response(endless, {headers: PLAYLIST_TYPE}))
        expect(await fetchPlaylistText(URL_, true)).toBeNull()
        expect(sentBytes).toBeLessThan(3 * 1024 * 1024)
    })
    it("reads letters that are cut between two pieces", async () => {
        const bytes = new TextEncoder().encode("#EXTM3U\n#é")
        const pieces = new ReadableStream<Uint8Array>({
            start(controller) {
                controller.enqueue(bytes.slice(0, -1))
                controller.enqueue(bytes.slice(-1))
                controller.close()
            },
        })
        fetchMock.mockResolvedValue(new Response(pieces, {headers: PLAYLIST_TYPE}))
        expect(await fetchPlaylistText(URL_, true)).toBe("#EXTM3U\n#é")
    })
    it("accepts a wrong content type when the content is small and looks like a playlist", async () => {
        fetchMock.mockResolvedValue(new Response("#EXTM3U\n", {headers: {"Content-Type": "text/plain"}}))
        expect(await fetchPlaylistText(URL_, true)).toBe("#EXTM3U\n")
    })
    it.each([
        ["errors", () => new Response("#EXTM3U", {status: 403, headers: PLAYLIST_TYPE})],
        ["other contents", () => new Response("<html>", {headers: PLAYLIST_TYPE})],
        ["huge answers", () => new Response("#EXTM3U" + "x".repeat(3 * 1024 * 1024), {headers: PLAYLIST_TYPE})],
    ])("refuses %s", async (_, createResponse) => {
        fetchMock.mockResolvedValue(createResponse())
        expect(await fetchPlaylistText(URL_, true)).toBeNull()
    })
    it("only loads web addresses", async () => {
        expect(await fetchPlaylistText("file:///etc/passwd", true)).toBeNull()
        expect(fetchMock).not.toHaveBeenCalled()
    })
    it("asks the page when the server refuses the extension", async () => {
        fetchMock.mockRejectedValue(new TypeError("blocked"))
        fakeBrowser.tabs.sendMessage.mockResolvedValue("#EXTM3U" as never)
        expect(await loadPlaylist(5, URL_, 2, true)).toBe("#EXTM3U")
        expect(fakeBrowser.tabs.sendMessage)
            .toHaveBeenCalledWith(5, {type: OverlayMessages.LOAD_PLAYLIST, url: URL_, withCookies: true}, {frameId: 2})
    })
    it.each([
        ["a private window", {incognito: true}],
        ["a container", {incognito: false, cookieStoreId: "firefox-container-1"}],
    ])("only reads the playlists of %s from the page, which has the right cookies", async (_, tab) => {
        fetchMock.mockResolvedValue(new Response("#EXTM3U", {headers: PLAYLIST_TYPE}))
        fakeBrowser.tabs.get.mockResolvedValueOnce({id: 5, ...tab})
        fakeBrowser.tabs.sendMessage.mockResolvedValue("#EXTM3U\n#page" as never)
        expect(await loadPlaylist(5, URL_, 2, true)).toBe("#EXTM3U\n#page")
        expect(fetchMock).not.toHaveBeenCalled()
    })
    it("reads the playlists of ordinary tabs without the page", async () => {
        fetchMock.mockResolvedValue(new Response("#EXTM3U", {headers: PLAYLIST_TYPE}))
        fakeBrowser.tabs.get.mockResolvedValueOnce({id: 5, incognito: false, cookieStoreId: "firefox-default"})
        expect(await loadPlaylist(5, URL_, 2, true)).toBe("#EXTM3U")
        expect(fakeBrowser.tabs.sendMessage).not.toHaveBeenCalled()
    })
    it("waits for pages whose video starts before the extension is ready", async () => {
        vi.useFakeTimers()
        fetchMock.mockRejectedValue(new TypeError("blocked"))
        fakeBrowser.tabs.sendMessage
            .mockRejectedValueOnce(new Error("no receiver"))
            .mockRejectedValueOnce(new Error("no receiver"))
            .mockResolvedValue("#EXTM3U" as never)
        const loading = loadPlaylist(5, URL_, 2, true)
        await vi.runAllTimersAsync()
        expect(await loading).toBe("#EXTM3U")
    })
    it("does not insist when the server refuses the page too", async () => {
        fetchMock.mockRejectedValue(new TypeError("blocked"))
        fakeBrowser.tabs.sendMessage.mockResolvedValue(null as never)
        expect(await loadPlaylist(5, URL_, 2, true)).toBeNull()
        expect(fakeBrowser.tabs.sendMessage).toHaveBeenCalledTimes(1)
    })
    it("gives up quietly when the page never answers", async () => {
        vi.useFakeTimers()
        fetchMock.mockRejectedValue(new TypeError("blocked"))
        fakeBrowser.tabs.sendMessage.mockRejectedValue(new Error("no receiver"))
        const loading = loadPlaylist(5, URL_, 2, true)
        await vi.runAllTimersAsync()
        expect(await loading).toBeNull()
    })
})
