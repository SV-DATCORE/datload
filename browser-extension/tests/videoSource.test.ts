import {describe, expect, it} from "vitest";
import {getDownloadOptions, getUnavailableReason, VideoSnapshot} from "~/overlay/VideoSource";
import {OverlayMedia} from "~/overlay/OverlayProtocol";

function video(overrides: Partial<VideoSnapshot> = {}): VideoSnapshot {
    return {
        src: "blob:https://site.test/1", duration: 60, isProtected: false, isCamera: false, sourceStartedAt: 10_000,
        ...overrides,
    }
}

function hls(overrides: Partial<OverlayMedia> = {}): OverlayMedia {
    return {
        id: "m1", type: "hls", sourceUrls: ["https://cdn.test/720.m3u8"],
        durationSeconds: 60, detectedAt: 10_000, isSilent: false, ...overrides,
    }
}

describe("getDownloadOptions", () => {
    it("offers a direct file for a plain video", () => {
        const options = getDownloadOptions(video({src: "https://cdn.test/a.mp4"}), [])
        expect(options).toEqual([expect.objectContaining({target: {kind: "direct", url: "https://cdn.test/a.mp4"}})])
    })
    it("adds the size the browser reported for a direct file", () => {
        const known = hls({type: "http", sourceUrls: ["https://cdn.test/a.mp4"], size: "4.00 MB"})
        const [option] = getDownloadOptions(video({src: "https://cdn.test/a.mp4"}), [known])
        expect(option.details).toContain("4.00 MB")
    })
    it("offers nothing for protected videos", () => {
        expect(getDownloadOptions(video({isProtected: true}), [hls()])).toEqual([])
        expect(getDownloadOptions(video({src: "https://cdn.test/a.mp4", isProtected: true}), [])).toEqual([])
    })
    it("offers nothing for camera streams and videos without a source", () => {
        expect(getDownloadOptions(video({src: ""}), [hls()])).toEqual([])
    })
    it("offers nothing for a stream the app cannot download", () => {
        expect(getDownloadOptions(video(), [])).toEqual([])
        expect(getDownloadOptions(video(), [hls({type: "http"})])).toEqual([])
    })
    it("never offers a stream that is known to be impossible to download", () => {
        const media = [hls({id: "ok"}), hls({id: "locked", unavailable: "protected"})]
        expect(getDownloadOptions(video(), media).map(o => o.target)).toEqual([{kind: "media", id: "ok"}])
        const playlist = hls({unavailable: "format"})
        expect(getDownloadOptions(video({src: playlist.sourceUrls[0]}), [playlist])).toEqual([])
        // the address does not say that it is a playlist
        const unnamed = hls({unavailable: "live", sourceUrls: ["https://cdn.test/playlist/1"]})
        expect(getDownloadOptions(video({src: "https://cdn.test/playlist/1"}), [unnamed])).toEqual([])
        expect(getUnavailableReason(video({src: "https://cdn.test/playlist/1"}), [unnamed])).toBe("live")
    })
    it("lists stream qualities from best to worst", () => {
        const options = getDownloadOptions(video(), [
            hls({id: "low", height: 360}), hls({id: "high", height: 1080}), hls({id: "mid", height: 720}),
        ])
        expect(options.map(o => o.title)).toEqual(["1080p", "720p", "360p"])
    })
    it("sorts equal heights by bitrate", () => {
        const options = getDownloadOptions(video(), [
            hls({id: "a", height: 720, bandwidth: 1_000_000}), hls({id: "b", height: 720, bandwidth: 3_000_000}),
        ])
        expect(options.map(o => o.target)).toEqual([{kind: "media", id: "b"}, {kind: "media", id: "a"}])
    })
    it("uses the length to tell two videos of one page apart", () => {
        const media = [hls({id: "short", durationSeconds: 60.4}), hls({id: "long", durationSeconds: 1800})]
        expect(getDownloadOptions(video({duration: 60}), media).map(o => o.target)).toEqual([{kind: "media", id: "short"}])
        expect(getDownloadOptions(video({duration: 1805}), media).map(o => o.target)).toEqual([{kind: "media", id: "long"}])
    })
    it("keeps the closest length when two videos last almost the same time", () => {
        const media = [
            hls({id: "other", durationSeconds: 16.5, sourceUrls: ["https://cdn.test/b.m3u8"]}),
            hls({id: "mine", durationSeconds: 15, sourceUrls: ["https://cdn.test/a.m3u8"]}),
        ]
        expect(getDownloadOptions(video({duration: 15.1}), media).map(o => o.target)).toEqual([{kind: "media", id: "mine"}])
    })
    it("tells two videos of the same length apart by the time they started", () => {
        const qualitiesOf = (name: string, detectedAt: number) => [360, 720].map(height => hls({
            id: `${name}${height}`, height, detectedAt,
            sourceUrls: [`https://cdn.test/${name}/${height}.m3u8`, `https://cdn.test/${name}/master.m3u8`],
        }))
        const media = [...qualitiesOf("first", 10_000), ...qualitiesOf("second", 90_000)]
        const idsAt = (sourceStartedAt: number) =>
            getDownloadOptions(video({sourceStartedAt}), media).map(o => o.target)
        expect(idsAt(9_500)).toEqual([{kind: "media", id: "first720"}, {kind: "media", id: "first360"}])
        expect(idsAt(91_000)).toEqual([{kind: "media", id: "second720"}, {kind: "media", id: "second360"}])
    })
    it("offers nothing when every known stream has another length", () => {
        expect(getDownloadOptions(video({duration: 60}), [hls({durationSeconds: 1800})])).toEqual([])
    })
    it("ignores streams of the previous video while the length is unknown", () => {
        const media = [hls({id: "old", detectedAt: 1_000}), hls({id: "new", detectedAt: 120_000})]
        const options = getDownloadOptions(video({duration: NaN, sourceStartedAt: 119_000}), media)
        expect(options.map(o => o.target)).toEqual([{kind: "media", id: "new"}])
    })
    it("keeps streams loaded long before the video started when there is nothing newer", () => {
        const options = getDownloadOptions(video({duration: NaN, sourceStartedAt: 900_000}), [hls({detectedAt: 1_000})])
        expect(options).toHaveLength(1)
    })
    it("matches a playlist used directly as source with its qualities", () => {
        const media = [
            hls({id: "mine", sourceUrls: ["https://cdn.test/720.m3u8", "https://cdn.test/master.m3u8?t=1"]}),
            hls({id: "other", sourceUrls: ["https://cdn.test/else.m3u8"]}),
        ]
        const options = getDownloadOptions(video({src: "https://cdn.test/master.m3u8?t=1"}), media)
        expect(options.map(o => o.target)).toEqual([{kind: "media", id: "mine"}])
    })
    it("offers nothing for a playlist the app cannot download", () => {
        expect(getDownloadOptions(video({src: "https://cdn.test/live.m3u8"}), [])).toEqual([])
    })
    it("describes a stream with its bitrate and length", () => {
        const [option] = getDownloadOptions(video({duration: 3725}), [hls({durationSeconds: 3725, bandwidth: 2_500_000})])
        expect(option).toMatchObject({title: null, details: [expect.stringMatching(/^2[.,]5\sMb/), "1:02:05"]})
    })
    it("marks streams whose sound is delivered separately", () => {
        const [option] = getDownloadOptions(video(), [hls({isSilent: true, height: 720})])
        expect(option.isSilent).toBe(true)
    })
})

describe("getUnavailableReason", () => {
    it("explains copy protections first", () => {
        expect(getUnavailableReason(video({isProtected: true}), [hls({unavailable: "live"})])).toBe("protected")
    })
    it("gives the reason found for the stream of this video", () => {
        const media = [
            hls({id: "mine", unavailable: "format"}),
            hls({id: "other", unavailable: "protected", durationSeconds: 1800, sourceUrls: ["https://cdn.test/b.m3u8"]}),
        ]
        expect(getUnavailableReason(video({duration: 60}), media)).toBe("format")
        expect(getUnavailableReason(video({duration: 1800}), media)).toBe("protected")
    })
    it("gives the reason of a playlist used directly as source", () => {
        const src = "https://cdn.test/720.m3u8"
        expect(getUnavailableReason(video({src}), [hls({unavailable: "protected"})])).toBe("protected")
        expect(getUnavailableReason(video({src}), [])).toBe("notFound")
    })
    it("recognizes a live by its endless length", () => {
        expect(getUnavailableReason(video({duration: Infinity}), [])).toBe("live")
    })
    it("explains protected streams and lives, which have no length to compare", () => {
        const locked = hls({unavailable: "protected", durationSeconds: undefined})
        const live = hls({unavailable: "live", durationSeconds: undefined})
        expect(getUnavailableReason(video({duration: 60}), [locked])).toBe("protected")
        expect(getUnavailableReason(video({duration: Infinity}), [locked])).toBe("protected")
        expect(getUnavailableReason(video({duration: 3_600}), [live])).toBe("live")
    })
    it("prefers the stream that has the length of the video", () => {
        const media = [hls({unavailable: "live", durationSeconds: undefined}), hls({unavailable: "format"})]
        expect(getUnavailableReason(video({duration: 60}), media)).toBe("format")
    })
    it("admits when nothing is known about the stream", () => {
        expect(getUnavailableReason(video(), [])).toBe("notFound")
    })
    it("asks to start a player that has no video yet", () => {
        expect(getUnavailableReason(video({src: "", duration: NaN}), [])).toBe("notStarted")
    })
    it("leaves cameras and calls alone", () => {
        expect(getUnavailableReason(video({src: "", isCamera: true}), [])).toBeNull()
    })
})
