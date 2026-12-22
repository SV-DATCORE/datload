import {beforeEach, describe, expect, it, vi} from "vitest";
import {NetworkError} from "~/backend/BackendError";
import {OverlayService, OverlayServiceDependencies} from "~/background/overlay/OverlayService";
import {DownloadRequestItem} from "~/interfaces/DownloadRequestItem";
import {DetectedMedia} from "~/media/MediaOnTab";
import {DownloadTarget, OverlayMessages} from "~/overlay/OverlayProtocol";

const sender = {tab: {id: 4, url: "https://site.test/watch?v=1", title: "Ma vidéo: été"}, frameId: 0, url: "https://site.test/watch?v=1"}

const stream: DetectedMedia = {
    id: "stream-1", type: "hls", url: "https://cdn.test/720.m3u8",
    sourceUrls: ["https://cdn.test/720.m3u8", "https://cdn.test/master.m3u8"], frameIds: [0], detectedAt: 5,
    requestHeaders: {cookie: "secret=1", referer: "https://site.test/"}, isSilent: false, height: 720, durationSeconds: 60,
}
const file: DetectedMedia = {
    id: "file-1", type: "http", url: "https://cdn.test/a.mp4", sourceUrls: ["https://cdn.test/a.mp4"], frameIds: [0],
    detectedAt: 5, requestHeaders: {cookie: "secret=2"}, isSilent: false, sizeBytes: 5 * 1024 * 1024,
}

describe("OverlayService", () => {
    let dependencies: { [K in keyof OverlayServiceDependencies]: ReturnType<typeof vi.fn<any>> }
    let service: OverlayService

    beforeEach(() => {
        dependencies = {
            getMedia: vi.fn(() => [stream, file]),
            startDocument: vi.fn(),
            isEnabledFor: vi.fn(() => true),
            shouldSendHeaders: vi.fn(() => true),
            getHeadersForUrl: vi.fn(async () => ({Cookie: "fresh=1"})),
            sendToApp: vi.fn(async () => true),
        }
        service = new OverlayService(dependencies as unknown as OverlayServiceDependencies)
    })
    const download = (target: DownloadTarget, from: object = sender) =>
        service.handleMessage({type: OverlayMessages.DOWNLOAD, target}, from)
    const sentItems = () => dependencies.sendToApp.mock.calls.map(call => (call[0] as DownloadRequestItem[])[0])
    const sentItem = () => sentItems()[0]

    it("leaves the messages of the rest of the extension alone", () => {
        expect(service.handleMessage({type: "other"}, sender)).toBeUndefined()
        expect(service.handleMessage("text", sender)).toBeUndefined()
        expect(service.handleMessage({type: OverlayMessages.GET_STATE, documentStartedAt: 1}, {})).toBeUndefined()
    })
    it("describes the media of the frame without its cookies", async () => {
        const state = await service.handleMessage({type: OverlayMessages.GET_STATE, documentStartedAt: 3}, sender)
        expect(state).toEqual({
            enabled: true,
            media: [
                expect.objectContaining({id: "stream-1", height: 720, durationSeconds: 60}),
                expect.objectContaining({id: "file-1", size: expect.stringMatching(/^5[.,]0\sM/)}),
            ],
        })
        expect(JSON.stringify(state)).not.toContain("secret")
        expect(dependencies.getMedia).toHaveBeenCalledWith(4, 0)
    })
    it("forgets the previous page when the main document starts, not when a frame does", async () => {
        await service.handleMessage({type: OverlayMessages.GET_STATE, documentStartedAt: 3}, {...sender, frameId: 8})
        expect(dependencies.startDocument).not.toHaveBeenCalled()
        await service.handleMessage({type: OverlayMessages.GET_STATE, documentStartedAt: 3}, sender)
        expect(dependencies.startDocument).toHaveBeenCalledWith(4, 3)
    })
    it("hides everything on ignored sites", async () => {
        dependencies.isEnabledFor.mockReturnValue(false)
        expect(await service.handleMessage({type: OverlayMessages.GET_STATE, documentStartedAt: 3}, sender))
            .toEqual({enabled: false, media: []})
        expect(dependencies.isEnabledFor).toHaveBeenCalledWith(["https://site.test/watch?v=1", "https://site.test/watch?v=1"])
    })
    it("sends a stream with the headers of the player and a safe name", async () => {
        expect(await download({kind: "media", id: "stream-1"})).toEqual({ok: true})
        expect(sentItem()).toMatchObject({
            type: "hls", link: "https://cdn.test/720.m3u8", headers: stream.requestHeaders,
            downloadPage: "https://site.test/watch?v=1",
        })
        expect(sentItem().suggestedName).toMatch(/^Ma vidéo_ été-[a-z]{6}-720p\.ts$/)
        expect(dependencies.sendToApp.mock.calls[0][1]).toEqual({tabId: 4})
    })
    it("names the file after what the app makes of the stream", async () => {
        dependencies.getMedia.mockReturnValue([{...stream, container: "mp4"}])
        await download({kind: "media", id: "stream-1"})
        expect(sentItem().suggestedName).toMatch(/-720p\.mp4$/)
    })
    it("tells the page why a stream cannot be downloaded, and never sends it", async () => {
        dependencies.getMedia.mockReturnValue([{...stream, unavailable: "protected"}])
        expect(await service.handleMessage({type: OverlayMessages.GET_STATE, documentStartedAt: 3}, sender))
            .toMatchObject({media: [{id: "stream-1", unavailable: "protected"}]})
        expect(await download({kind: "media", id: "stream-1"})).toEqual({ok: false, error: "gone"})
        expect(await download({kind: "direct", url: stream.url})).toEqual({ok: false, error: "gone"})
        expect(dependencies.sendToApp).not.toHaveBeenCalled()
    })
    it("lets the app name direct files", async () => {
        await download({kind: "direct", url: "https://cdn.test/a.mp4"})
        expect(sentItem()).toMatchObject({
            type: "http", link: "https://cdn.test/a.mp4", headers: {cookie: "secret=2"}, suggestedName: null,
        })
    })
    it("refuses excluded video hosts before reading cookies", async () => {
        expect(await download({kind: "direct", url: "https://r1.googlevideo.com/video.mp4"}))
            .toEqual({ok: false, error: "gone"})
        expect(dependencies.getHeadersForUrl).not.toHaveBeenCalled()
        expect(dependencies.sendToApp).not.toHaveBeenCalled()
    })
    it("prepares headers for a file that was loaded before the extension", async () => {
        await download({kind: "direct", url: "https://cdn.test/new.mp4"})
        expect(sentItem().headers).toEqual({Cookie: "fresh=1", Referer: "https://site.test/"})
        expect(dependencies.getHeadersForUrl).toHaveBeenCalledWith("https://cdn.test/new.mp4", 4)
    })
    it("gives the full page address to the same site only", async () => {
        await download({kind: "direct", url: "https://site.test/new.mp4"})
        expect(sentItem().headers?.Referer).toBe("https://site.test/watch?v=1")
    })
    it("sends no headers when the user turned them off", async () => {
        dependencies.shouldSendHeaders.mockReturnValue(false)
        await download({kind: "media", id: "stream-1"})
        await download({kind: "direct", url: "https://cdn.test/new.mp4"})
        expect(sentItems().map(item => item.headers)).toEqual([null, null])
    })
    it("uses the page of the tab for frames without an address of their own", async () => {
        await download({kind: "direct", url: "https://cdn.test/new.mp4"}, {...sender, frameId: 3, url: "about:blank"})
        expect(sentItem().headers?.Referer).toBe("https://site.test/")
    })
    it("reports a media that is no longer known", async () => {
        expect(await download({kind: "media", id: "old"})).toEqual({ok: false, error: "gone"})
        expect(dependencies.sendToApp).not.toHaveBeenCalled()
    })
    it.each(["javascript:alert(1)", "file:///C:/secret.mp4", "data:video/mp4,x", "not a url"])(
        "refuses the address %s", async (url) => {
            expect(await download({kind: "direct", url})).toEqual({ok: false, error: "gone"})
            expect(dependencies.sendToApp).not.toHaveBeenCalled()
        })
    it("tells an app that is closed from an app that refuses", async () => {
        dependencies.sendToApp.mockRejectedValueOnce(new NetworkError())
        expect(await download({kind: "media", id: "stream-1"})).toEqual({ok: false, error: "unreachable"})
        dependencies.sendToApp.mockRejectedValueOnce(new Error("400"))
        expect(await download({kind: "media", id: "stream-1"})).toEqual({ok: false, error: "rejected"})
        dependencies.sendToApp.mockResolvedValueOnce(false)
        expect(await download({kind: "media", id: "stream-1"})).toEqual({ok: false, error: "rejected"})
    })
})
