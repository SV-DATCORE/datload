import {afterEach, beforeEach, describe, expect, it, vi} from "vitest";
import {findVideos} from "~/overlay/VideoFinder";

describe("findVideos", () => {
    beforeEach(() => document.body.replaceChildren())
    afterEach(() => {
        vi.unstubAllEnvs()
        vi.unstubAllGlobals()
    })

    it("finds videos of the page", () => {
        document.body.append(document.createElement("video"), document.createElement("video"))
        expect(findVideos(document).videos).toHaveLength(2)
    })
    it("finds videos inside nested web components", () => {
        const outer = document.createElement("media-player")
        const inner = document.createElement("media-core")
        const video = document.createElement("video")
        inner.attachShadow({mode: "open"}).append(video)
        outer.attachShadow({mode: "open"}).append(inner)
        document.body.append(outer)

        const found = findVideos(document)
        expect(found.videos).toEqual([video])
        expect(found.shadowRoots).toEqual([outer.shadowRoot, inner.shadowRoot])
    })
    it("uses Firefox element.openOrClosedShadowRoot without calling Chrome DOM API on Firefox", () => {
        vi.stubEnv("EXTENSION_TARGET", "firefox")
        const chromeOpen = vi.fn(() => null)
        vi.stubGlobal("chrome", {dom: {openOrClosedShadowRoot: chromeOpen}})
        const host = document.createElement("video-player")
        const closed = host.attachShadow({mode: "closed"})
        const video = document.createElement("video")
        closed.append(video)
        Object.defineProperty(host, "openOrClosedShadowRoot", {value: closed, configurable: true})
        document.body.append(host)

        const found = findVideos(document)
        expect(found.videos).toEqual([video])
        expect(chromeOpen).not.toHaveBeenCalled()
    })
    it("falls back to chrome.dom.openOrClosedShadowRoot on Chromium", () => {
        vi.stubEnv("EXTENSION_TARGET", "chrome")
        const host = document.createElement("video-player")
        const closed = host.attachShadow({mode: "closed"})
        const video = document.createElement("video")
        closed.append(video)
        const chromeOpen = vi.fn(() => closed)
        vi.stubGlobal("chrome", {dom: {openOrClosedShadowRoot: chromeOpen}})
        document.body.append(host)

        const found = findVideos(document)
        expect(found.videos).toEqual([video])
        expect(chromeOpen).toHaveBeenCalledWith(host)
    })
    it("returns nothing for a page without videos", () => {
        expect(findVideos(document)).toEqual({videos: [], shadowRoots: []})
    })
})
