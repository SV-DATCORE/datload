import {beforeEach, describe, expect, it, vi} from "vitest";
import {OverlayClient} from "~/overlay/OverlayClient";
import {OverlayMessages} from "~/overlay/OverlayProtocol";
import {fakeBrowser} from "./fakeBrowser";

describe("OverlayClient", () => {
    const client = new OverlayClient()
    beforeEach(() => {
        fakeBrowser.runtime.sendMessage.mockReset()
        fakeBrowser.runtime.onMessage.clear()
        fakeBrowser.runtime.id = "test-extension"
    })

    it("asks for the state of its frame", async () => {
        const state = {enabled: true, media: []}
        fakeBrowser.runtime.sendMessage.mockResolvedValue(state)
        expect(await client.getState(12)).toBe(state)
        expect(fakeBrowser.runtime.sendMessage)
            .toHaveBeenCalledWith({type: OverlayMessages.GET_STATE, documentStartedAt: 12})
    })
    it("waits when the background is not ready", async () => {
        fakeBrowser.runtime.sendMessage.mockRejectedValueOnce(new Error("no receiver"))
        expect(await client.getState(1)).toBeNull()
        fakeBrowser.runtime.sendMessage.mockResolvedValueOnce(undefined)
        expect(await client.getState(1)).toBeNull()
    })
    it("returns the answer of the background", async () => {
        fakeBrowser.runtime.sendMessage.mockResolvedValue({ok: true})
        expect(await client.download({kind: "media", id: "x"})).toEqual({ok: true})
    })
    it("asks to reload the page after an update of the extension", async () => {
        fakeBrowser.runtime.sendMessage.mockRejectedValue(new Error("Extension context invalidated."))
        expect(await client.download({kind: "media", id: "x"})).toEqual({ok: false, error: "rejected"})
        fakeBrowser.runtime.id = undefined
        expect(await client.download({kind: "media", id: "x"})).toEqual({ok: false, error: "reload"})
    })
    it("reacts to the background and ignores everything else", async () => {
        vi.stubGlobal("fetch", vi.fn(async () => new Response("#EXTM3U")))
        const onStateChanged = vi.fn()
        client.listen(onStateChanged)
        expect(fakeBrowser.runtime.onMessage.emit({type: "other"})).toEqual([undefined])
        expect(fakeBrowser.runtime.onMessage.emit(null)).toEqual([undefined])
        expect(onStateChanged).not.toHaveBeenCalled()
        fakeBrowser.runtime.onMessage.emit({type: OverlayMessages.STATE_CHANGED})
        expect(onStateChanged).toHaveBeenCalledTimes(1)
        const [playlist] = fakeBrowser.runtime.onMessage.emit({type: OverlayMessages.LOAD_PLAYLIST, url: "https://cdn.test/a.m3u8"})
        expect(await playlist).toBe("#EXTM3U")
        // cookies are only sent when the background asks for it
        expect(fetch).toHaveBeenCalledWith("https://cdn.test/a.m3u8", expect.objectContaining({credentials: "omit"}))
        vi.unstubAllGlobals()
    })
})
