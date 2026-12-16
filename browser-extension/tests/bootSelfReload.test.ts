import {afterEach, beforeEach, describe, expect, it, vi} from "vitest";
import {bootSelfReload, CHECK_INTERVAL_MS} from "~/background/update/BootSelfReload";
import {fakeBrowser} from "./fakeBrowser";

describe("boot of the self reload", () => {
    const fetchFile = vi.fn(async () => new Response(process.env.EXTENSION_BUILD_ID))
    const runtime = fakeBrowser.runtime as typeof fakeBrowser.runtime & Record<string, any>
    const originalManifest = runtime.getManifest
    let stop = () => {
    }
    let updateListeners: (() => void)[]

    beforeEach(() => {
        vi.useFakeTimers()
        vi.stubGlobal("fetch", fetchFile)
        fetchFile.mockClear()
        updateListeners = []
        runtime.reload = vi.fn()
        runtime.onUpdateAvailable = {
            addListener: (listener: () => void) => updateListeners.push(listener),
            removeListener: (listener: () => void) => {
                updateListeners = updateListeners.filter(it => it !== listener)
            },
        }
    })
    afterEach(() => {
        stop()
        runtime.getManifest = originalManifest
        vi.useRealTimers()
        vi.unstubAllGlobals()
    })

    it("looks at the installed files at once, then regularly", async () => {
        stop = bootSelfReload()
        expect(fetchFile).toHaveBeenCalledWith("chrome-extension://test/build-id.txt", {cache: "no-store"})
        await vi.advanceTimersByTimeAsync(CHECK_INTERVAL_MS)
        expect(fetchFile).toHaveBeenCalledTimes(2)
    })

    it("installs at once the update that a store has downloaded", () => {
        stop = bootSelfReload()
        updateListeners.forEach(listener => listener())
        expect(runtime.reload).toHaveBeenCalledOnce()
    })

    it("leaves the files alone when a store takes care of them", () => {
        runtime.getManifest = () => ({manifest_version: 3, update_url: "https://store.test/crx"}) as any
        stop = bootSelfReload()
        expect(fetchFile).not.toHaveBeenCalled()
        expect(updateListeners).toHaveLength(1)
    })

    it("stops when the extension closes", async () => {
        bootSelfReload()()
        fetchFile.mockClear()
        await vi.advanceTimersByTimeAsync(CHECK_INTERVAL_MS * 3)
        expect(fetchFile).not.toHaveBeenCalled()
        expect(updateListeners).toHaveLength(0)
    })
})
