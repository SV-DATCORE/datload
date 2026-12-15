import {afterEach, beforeEach, describe, expect, it, vi} from "vitest";
import {bootOverlay} from "~/background/overlay/BootOverlay";
import * as Configs from "~/configs/Config";
import {MediaRegistry} from "~/media/MediaRegistry";
import {OverlayMessages, OverlayState} from "~/overlay/OverlayProtocol";
import * as Platform from "~/utils/platform/Platform";
import {fakeBrowser} from "./fakeBrowser";

// talks to the app and to pages through libraries that only load in a real extension
vi.mock("~/background/actions", () => ({getHeadersForUrl: vi.fn(), sendToApp: vi.fn()}))

const PAGE = "https://site.test/watch"
const FILE = "https://cdn.test/a.mp4"

describe("video buttons in the background", () => {
    let registry: MediaRegistry
    let stored: Record<string, unknown> = {}

    const getState = async (url = PAGE, frameId = 0): Promise<OverlayState> => {
        const answers = fakeBrowser.runtime.onMessage.emit(
            {type: OverlayMessages.GET_STATE, documentStartedAt: 0},
            {tab: {id: 1, url, title: "Page"}, frameId, url},
        )
        return await answers[0] as OverlayState
    }
    const changeSettings = async (changes: Record<string, unknown>) => {
        stored = {...stored, ...changes}
        fakeBrowser.storage.local.onChanged.emit()
        await vi.advanceTimersByTimeAsync(0)
    }
    const detect = (tabId: number, url = FILE) => registry.onMediaDetected(tabId, 0, {
        type: "media", mediaType: "http", url,
        requestHeaders: new Headers({Cookie: "secret=1"}), responseHeaders: new Headers(),
    })

    beforeEach(async () => {
        vi.useFakeTimers()
        stored = {}
        fakeBrowser.storage.local.get.mockImplementation(async () => stored)
        fakeBrowser.tabs.query.mockResolvedValue([{id: 1}, {id: 2}, {}])
        fakeBrowser.tabs.sendMessage.mockReset()
        fakeBrowser.runtime.onMessage.clear()
        await Platform.boot({getPlatformInfo: async () => ({os: "win", arch: "x86-64"})})
        await Configs.boot()
        await changeSettings({})
        registry = bootOverlay()
        await vi.advanceTimersByTimeAsync(0)
    })
    afterEach(() => vi.useRealTimers())

    it("wakes up the pages that were opened before it", () => {
        expect(fakeBrowser.tabs.sendMessage.mock.calls).toEqual([
            [1, {type: OverlayMessages.STATE_CHANGED}], [2, {type: OverlayMessages.STATE_CHANGED}],
        ])
    })
    it("tells the tab, once, that new media can be downloaded", async () => {
        fakeBrowser.tabs.sendMessage.mockClear()
        await detect(1)
        await detect(1, "https://cdn.test/b.mp4")
        await vi.advanceTimersByTimeAsync(1_000)
        expect(fakeBrowser.tabs.sendMessage.mock.calls).toEqual([[1, {type: OverlayMessages.STATE_CHANGED}]])
        expect((await getState()).media.map(media => media.sourceUrls)).toEqual([[FILE], ["https://cdn.test/b.mp4"]])
    })
    it("survives tabs that cannot receive messages", async () => {
        fakeBrowser.tabs.sendMessage.mockRejectedValue(new Error("no receiver"))
        await detect(1)
        await vi.advanceTimersByTimeAsync(1_000)
        expect((await getState()).media).toHaveLength(1)
    })
    it("forgets closed tabs and ignores requests without tab", async () => {
        await detect(1)
        fakeBrowser.tabs.sendMessage.mockClear()
        fakeBrowser.tabs.onRemoved.emit(1)
        await detect(-1)
        await vi.advanceTimersByTimeAsync(1_000)
        expect((await getState()).media).toEqual([])
        expect(fakeBrowser.tabs.sendMessage).not.toHaveBeenCalled()
    })
    it.each(["https://www.youtube.com/watch?v=1", "https://ignored.test/page"])("stays off on %s", async (url) => {
        await changeSettings({blacklistedUrls: ["ignored.test"]})
        expect(await getState(url)).toEqual({enabled: false, media: []})
        expect((await getState()).enabled).toBe(true)
    })
    it("follows the setting without reloading the pages", async () => {
        fakeBrowser.tabs.sendMessage.mockClear()
        await changeSettings({port: 15152})
        expect(fakeBrowser.tabs.sendMessage).not.toHaveBeenCalled()
        await changeSettings({videoButtonEnabled: false})
        // the overlays of the previous tests are still subscribed, so each tab can be told several times
        const tabIds = fakeBrowser.tabs.sendMessage.mock.calls.map(([tabId]: unknown[]) => tabId)
        expect([...new Set(tabIds)]).toEqual([1, 2])
        expect((await getState()).enabled).toBe(false)
    })
})
