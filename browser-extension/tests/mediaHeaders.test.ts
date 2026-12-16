import {describe, expect, it} from "vitest";
import {forwardHeaders, getTotalSize, isPlayableFile, isPlaylist, toDownloadHeaders} from "~/media/MediaHeaders";

const captured = () => new Headers({
    "Cookie": "session=1", "Referer": "https://site.test/", "User-Agent": "UA", "Authorization": "Bearer x",
    "Range": "bytes=0-", "If-Range": "etag", "Host": "cdn.test", "Accept-Encoding": "identity;q=1",
})

describe("toDownloadHeaders", () => {
    it("keeps what servers check and drops what belongs to the player's own request", () => {
        expect(toDownloadHeaders(captured())).toEqual({
            "cookie": "session=1", "referer": "https://site.test/", "user-agent": "UA", "authorization": "Bearer x",
        })
    })
})

describe("forwardHeaders", () => {
    it("keeps everything for the same server", () => {
        const result = forwardHeaders(captured(), "https://cdn.test/a.m3u8", "https://cdn.test/b.m3u8")
        expect(result.get("cookie")).toBe("session=1")
    })
    it("never sends the cookies of one server to another", () => {
        const result = forwardHeaders(captured(), "https://cdn.test/a.m3u8", "https://other.test/b.m3u8")
        expect(result.has("cookie")).toBe(false)
        expect(result.has("authorization")).toBe(false)
        expect(result.get("referer")).toBe("https://site.test/")
    })
})

describe("isPlayableFile", () => {
    it.each(["video/mp4", "Video/WebM; codecs=vp9", "audio/mpeg"])("accepts %s", type => {
        expect(isPlayableFile(type)).toBe(true)
    })
    it.each([
        "video/mp2t", "video/iso.segment", "audio/mpegurl", "audio/x-mpegurl; charset=utf-8", "text/html", "", null,
    ])("refuses %s, which is not a whole file", type => {
        expect(isPlayableFile(type)).toBe(false)
    })
})

describe("isPlaylist", () => {
    it.each([
        ["https://cdn.test/a.m3u8", null],
        ["https://cdn.test/a.M3U8?token=1", "text/plain"],
        ["https://cdn.test/watch?id=1", "application/vnd.apple.mpegurl"],
        ["https://cdn.test/playlist/1", "application/x-mpegURL; charset=utf-8"],
        ["https://cdn.test/playlist/1", "audio/mpegurl"],
    ])("recognizes %s sent as %s", (url, type) => {
        expect(isPlaylist(url, type)).toBe(true)
    })
    it.each([
        ["https://cdn.test/segment0.ts", "video/mp2t"],
        ["https://cdn.test/api?next=a.m3u8", "application/json"],
        ["https://cdn.test/a.mp4", "video/mp4"],
        ["https://cdn.test/", null],
    ])("leaves %s sent as %s alone", (url, type) => {
        expect(isPlaylist(url, type)).toBe(false)
    })
})

describe("getTotalSize", () => {
    it("reads the complete size of a partial answer", () => {
        expect(getTotalSize(new Headers({"Content-Range": "bytes 100-199/5000", "Content-Length": "100"}))).toBe(5000)
    })
    it("falls back to the content length", () => {
        expect(getTotalSize(new Headers({"Content-Length": "100"}))).toBe(100)
    })
    it("does not guess when a partial answer hides its size", () => {
        expect(getTotalSize(new Headers({"Content-Range": "bytes 0-99/*", "Content-Length": "100"}))).toBeUndefined()
        expect(getTotalSize(new Headers())).toBeUndefined()
    })
})
