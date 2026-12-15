import {beforeEach, describe, expect, it} from "vitest";
import {findVideos} from "~/overlay/VideoFinder";

describe("findVideos", () => {
    beforeEach(() => document.body.replaceChildren())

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
    it("returns nothing for a page without videos", () => {
        expect(findVideos(document)).toEqual({videos: [], shadowRoots: []})
    })
})
