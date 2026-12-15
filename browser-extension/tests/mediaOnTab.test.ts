import {afterEach, beforeEach, describe, expect, it, vi} from "vitest";
import {InterceptedMediaResult, InterceptedMediaType} from "~/linkgrabber/LinkGrabberResponse";
import {LoadPlaylist, MediaOnTab} from "~/media/MediaOnTab";

const MASTER = `#EXTM3U
#EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=640x360,FRAME-RATE=25
low/index.m3u8
#EXT-X-STREAM-INF:BANDWIDTH=2800000,RESOLUTION=1280x720,FRAME-RATE=25
https://other.test/high.m3u8
`
const mediaPlaylist = (options: { extension?: string, end?: boolean, key?: string } = {}) => `#EXTM3U
#EXT-X-VERSION:3
#EXT-X-TARGETDURATION:10
${options.key ?? ""}
#EXTINF:10,
segment0.${options.extension ?? "ts"}
#EXTINF:5.5,
segment1.${options.extension ?? "ts"}
${options.end === false ? "" : "#EXT-X-ENDLIST"}
`

function intercepted(url: string, mediaType: InterceptedMediaType, response: Record<string, string> = {}): InterceptedMediaResult {
    return {
        type: "media", mediaType, url,
        requestHeaders: new Headers({"Cookie": "session=1", "Referer": "https://site.test/", "Range": "bytes=0-"}),
        responseHeaders: new Headers(response),
    }
}

describe("MediaOnTab", () => {
    let playlists: Record<string, string>
    let loadPlaylist: ReturnType<typeof vi.fn<LoadPlaylist>>
    let onChanged: ReturnType<typeof vi.fn<() => void>>
    let tab: MediaOnTab

    beforeEach(() => {
        vi.useFakeTimers()
        vi.setSystemTime(100_000)
        playlists = {
            "https://cdn.test/master.m3u8": MASTER,
            "https://cdn.test/low/index.m3u8": mediaPlaylist(),
            "https://other.test/high.m3u8": mediaPlaylist(),
        }
        loadPlaylist = vi.fn(async (url: string) => playlists[url] ?? null)
        onChanged = vi.fn()
        tab = new MediaOnTab(loadPlaylist, onChanged)
    })
    afterEach(() => vi.useRealTimers())

    it("lists every quality of a stream, with addresses resolved against the master playlist", async () => {
        await tab.process(intercepted("https://cdn.test/master.m3u8", "hls"), 0)

        const media = tab.getMediaForFrame(0)
        expect(media.map(m => [m.url, m.height, m.bandwidth])).toEqual([
            ["https://cdn.test/low/index.m3u8", 360, 800_000],
            ["https://other.test/high.m3u8", 720, 2_800_000],
        ])
        expect(media[0]).toMatchObject({type: "hls", durationSeconds: 15.5, isSilent: false, detectedAt: 100_000})
        expect(media[0].sourceUrls).toContain("https://cdn.test/master.m3u8")
        expect(onChanged).toHaveBeenCalled()
    })
    it("keeps the headers servers check, without leaking cookies to another server", async () => {
        await tab.process(intercepted("https://cdn.test/master.m3u8", "hls"), 0)
        const [low, high] = tab.getMediaForFrame(0)
        expect(low.requestHeaders).toEqual({cookie: "session=1", referer: "https://site.test/"})
        expect(high.requestHeaders).toEqual({referer: "https://site.test/"})
    })
    it("keeps the quality when the player requested the stream before the master was read", async () => {
        await tab.process(intercepted("https://cdn.test/low/index.m3u8", "hls"), 0)
        await tab.process(intercepted("https://cdn.test/master.m3u8", "hls"), 0)
        const low = tab.getMediaForFrame(0).filter(m => m.url.endsWith("low/index.m3u8"))
        expect(low).toHaveLength(1)
        expect(low[0].height).toBe(360)
    })
    it("accepts a stream that has a single quality", async () => {
        await tab.process(intercepted("https://cdn.test/low/index.m3u8", "hls"), 0)
        expect(tab.getMediaForFrame(0)).toHaveLength(1)
    })
    it.each([
        ["live streams", mediaPlaylist({end: false})],
        ["encrypted streams", mediaPlaylist({key: '#EXT-X-KEY:METHOD=AES-128,URI="key.bin"'})],
        ["segments the app cannot join", mediaPlaylist({extension: "m4s"})],
        ["empty playlists", "#EXTM3U\n#EXT-X-TARGETDURATION:10\n#EXT-X-ENDLIST\n"],
        ["broken playlists", "<html>not found</html>"],
    ])("ignores %s", async (_, content) => {
        playlists["https://cdn.test/x.m3u8"] = content
        await tab.process(intercepted("https://cdn.test/x.m3u8", "hls"), 0)
        expect(tab.getMediaForFrame(0)).toEqual([])
    })
    it("ignores the qualities of an encrypted master playlist", async () => {
        playlists["https://cdn.test/master.m3u8"] =
            MASTER.replace("#EXTM3U\n", '#EXTM3U\n#EXT-X-SESSION-KEY:METHOD=SAMPLE-AES,URI="skd://key"\n')
        await tab.process(intercepted("https://cdn.test/master.m3u8", "hls"), 0)
        await tab.process(intercepted("https://cdn.test/low/index.m3u8", "hls"), 0)
        expect(tab.getMediaForFrame(0)).toEqual([])
    })
    it("marks qualities whose sound is a separate stream", async () => {
        playlists["https://cdn.test/master.m3u8"] = `#EXTM3U
#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="a",NAME="fr",DEFAULT=YES,URI="audio.m3u8"
#EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=640x360,AUDIO="a"
low/index.m3u8
`
        await tab.process(intercepted("https://cdn.test/master.m3u8", "hls"), 0)
        expect(tab.getMediaForFrame(0)).toEqual([expect.objectContaining({isSilent: true, height: 360})])
    })
    it("leaves out audio only qualities and duplicated ones", async () => {
        playlists["https://cdn.test/master.m3u8"] = `${MASTER}#EXT-X-STREAM-INF:BANDWIDTH=64000,CODECS="mp4a.40.2"
audio/index.m3u8
#EXT-X-STREAM-INF:BANDWIDTH=2800000,RESOLUTION=1280x720,FRAME-RATE=25
https://backup.test/high.m3u8
`
        playlists["https://cdn.test/audio/index.m3u8"] = mediaPlaylist()
        playlists["https://backup.test/high.m3u8"] = mediaPlaylist()
        await tab.process(intercepted("https://cdn.test/master.m3u8", "hls"), 0)
        expect(tab.getMediaForFrame(0).map(m => m.height)).toEqual([360, 720])
    })
    it("does not read the same playlist twice, but remembers it was requested again", async () => {
        await tab.process(intercepted("https://cdn.test/master.m3u8", "hls"), 0)
        vi.setSystemTime(200_000)
        await tab.process(intercepted("https://cdn.test/master.m3u8", "hls"), 0)
        expect(loadPlaylist).toHaveBeenCalledTimes(3)
        expect(tab.getMediaForFrame(0).map(m => m.detectedAt)).toEqual([200_000, 200_000])
    })
    it("keeps the players of different frames apart", async () => {
        await tab.process(intercepted("https://cdn.test/low/index.m3u8", "hls"), 7)
        expect(tab.getMediaForFrame(0)).toEqual([])
        expect(tab.getMediaForFrame(7)).toHaveLength(1)
    })
    it("offers streams loaded by a worker to every frame", async () => {
        await tab.process(intercepted("https://cdn.test/low/index.m3u8", "hls"), -1)
        expect(tab.getMediaForFrame(3)).toHaveLength(1)
    })
    it("remembers the size and headers of direct files", async () => {
        await tab.process(intercepted("https://cdn.test/a.mp4", "http", {"Content-Length": "2048"}), 0)
        expect(tab.findByUrl("https://cdn.test/a.mp4")).toMatchObject({
            type: "http", sizeBytes: 2048, requestHeaders: {cookie: "session=1", referer: "https://site.test/"},
        })
    })
    it("finds a media by its id only", async () => {
        await tab.process(intercepted("https://cdn.test/low/index.m3u8", "hls"), 0)
        const [media] = tab.getMediaForFrame(0)
        expect(tab.findById(media.id)).toBe(media)
        expect(tab.findById("unknown")).toBeUndefined()
    })
    it("only sends cookies where the page sent them", async () => {
        await tab.process(intercepted("https://cdn.test/master.m3u8", "hls"), 4)
        expect(loadPlaylist.mock.calls).toEqual([
            ["https://cdn.test/master.m3u8", 4, true],
            ["https://cdn.test/low/index.m3u8", 4, true],
            ["https://other.test/high.m3u8", 4, false],
        ])
        loadPlaylist.mockClear()
        await tab.process({...intercepted("https://cdn.test/x.m3u8", "hls"), requestHeaders: new Headers()}, 4)
        expect(loadPlaylist).toHaveBeenCalledWith("https://cdn.test/x.m3u8", 4, false)
    })
    describe("when the qualities are on another server with its own cookies", () => {
        const HIGH = "https://other.test/high.m3u8"
        const fromPlayer = {
            ...intercepted(HIGH, "hls"), requestHeaders: new Headers({"Cookie": "cdn=1", "Referer": "https://site.test/"}),
        }

        it("uses the headers the player really sent", async () => {
            await tab.process(intercepted("https://cdn.test/master.m3u8", "hls"), 0)
            const id = tab.findByUrl(HIGH)?.id
            await tab.process(fromPlayer, 0)
            expect(tab.findByUrl(HIGH)).toMatchObject({id, height: 720, requestHeaders: {cookie: "cdn=1"}})
            expect(tab.getMediaForFrame(0)).toHaveLength(2)
        })
        it("asks again with them when the server refused the first try", async () => {
            let refuse: () => void = () => undefined
            loadPlaylist.mockImplementation((url, _, withCookies) => url === HIGH && !withCookies
                ? new Promise(resolve => {
                    refuse = () => resolve(null)
                })
                : Promise.resolve(playlists[url] ?? null))
            const firstTry = tab.process(intercepted("https://cdn.test/master.m3u8", "hls"), 0)
            await vi.waitFor(() => expect(loadPlaylist).toHaveBeenCalledWith(HIGH, 0, false))
            // the player can be faster than the extension
            await tab.process(fromPlayer, 0)
            refuse()
            await firstTry
            expect(tab.findByUrl(HIGH)).toMatchObject({height: 720, requestHeaders: {cookie: "cdn=1"}})
        })
        it("keeps them when the first try ends last", async () => {
            let accept: () => void = () => undefined
            loadPlaylist.mockImplementation((url, _, withCookies) => url === HIGH && !withCookies
                ? new Promise(resolve => {
                    accept = () => resolve(mediaPlaylist())
                })
                : Promise.resolve(playlists[url] ?? null))
            const firstTry = tab.process(intercepted("https://cdn.test/master.m3u8", "hls"), 0)
            await vi.waitFor(() => expect(loadPlaylist).toHaveBeenCalledWith(HIGH, 0, false))
            await tab.process(fromPlayer, 0)
            accept()
            await firstTry
            expect(tab.findByUrl(HIGH)).toMatchObject({requestHeaders: {cookie: "cdn=1"}})
            expect(tab.getMediaForFrame(0)).toHaveLength(2)
        })
    })
    it("does not follow playlists that lead to other lists of playlists", async () => {
        playlists["https://cdn.test/low/index.m3u8"] = MASTER.replaceAll("index.m3u8", "again/index.m3u8")
        await tab.process(intercepted("https://cdn.test/master.m3u8", "hls"), 0)
        expect(loadPlaylist).toHaveBeenCalledTimes(3)
        expect(tab.getMediaForFrame(0).map(m => m.height)).toEqual([720])
    })
    it("does not let a website reach the local network", async () => {
        playlists["https://cdn.test/master.m3u8"] = MASTER.replace("https://other.test/high.m3u8", "http://192.168.1.1/high")
        await tab.process(intercepted("https://cdn.test/master.m3u8", "hls"), 0)
        expect(loadPlaylist.mock.calls.map(([url]) => url)).not.toContain("http://192.168.1.1/high")
    })
    it("still reads the streams of a server of the local network", async () => {
        playlists["http://192.168.1.5/master.m3u8"] = MASTER
        playlists["http://192.168.1.5/low/index.m3u8"] = mediaPlaylist()
        await tab.process(intercepted("http://192.168.1.5/master.m3u8", "hls"), 0)
        expect(tab.getMediaForFrame(0).map(m => m.height)).toEqual([360, 720])
    })
    it("tries again when a playlist could not be loaded the first time", async () => {
        loadPlaylist.mockResolvedValueOnce(null)
        await tab.process(intercepted("https://cdn.test/low/index.m3u8", "hls"), 0)
        expect(tab.getMediaForFrame(0)).toEqual([])
        await tab.process(intercepted("https://cdn.test/low/index.m3u8", "hls"), 0)
        expect(tab.getMediaForFrame(0)).toHaveLength(1)
    })
    it("stays quiet while a player reads the parts of the same file", async () => {
        await tab.process(intercepted("https://cdn.test/a.mp4", "http"), 0)
        onChanged.mockClear()
        await tab.process(intercepted("https://cdn.test/a.mp4", "http"), 0)
        expect(onChanged).not.toHaveBeenCalled()
        await tab.process(intercepted("https://cdn.test/a.mp4", "http"), 2)
        expect(onChanged).toHaveBeenCalledTimes(1)
        expect(tab.getMediaForFrame(2)).toHaveLength(1)
    })
    it("still knows the file when the page is reloaded", async () => {
        tab.startDocument(90_000)
        await tab.process(intercepted("https://cdn.test/a.mp4", "http"), 0)
        // the new page asks for its video before it announces itself
        vi.setSystemTime(150_100)
        await tab.process(intercepted("https://cdn.test/a.mp4", "http"), 0)
        tab.startDocument(150_000)
        expect(tab.findByUrl("https://cdn.test/a.mp4")).toBeDefined()
    })
    it("finds the streams of a page again when the user goes back to it", async () => {
        tab.startDocument(90_000)
        await tab.process(intercepted("https://cdn.test/low/index.m3u8", "hls"), 0)
        tab.startDocument(150_000)
        vi.setSystemTime(160_000)
        await tab.process(intercepted("https://other.test/high.m3u8", "hls"), 0)
        expect(tab.getMediaForFrame(0).map(m => m.url)).toEqual(["https://other.test/high.m3u8"])

        tab.startDocument(90_000)
        expect(tab.getMediaForFrame(0).map(m => m.url)).toEqual(["https://cdn.test/low/index.m3u8"])
        tab.startDocument(150_000)
        expect(tab.getMediaForFrame(0).map(m => m.url)).toEqual(["https://other.test/high.m3u8"])
    })
    it("offers nothing on an older page that it does not remember", async () => {
        tab.startDocument(95_000)
        await tab.process(intercepted("https://cdn.test/low/index.m3u8", "hls"), 0)
        tab.startDocument(50_000)
        expect(tab.getMediaForFrame(0)).toEqual([])
    })
    it("only remembers the last pages", async () => {
        tab.startDocument(90_000)
        await tab.process(intercepted("https://cdn.test/low/index.m3u8", "hls"), 0)
        for (let page = 1; page <= 10; page++) {
            tab.startDocument(100_000 + page)
        }
        tab.startDocument(90_000)
        expect(tab.getMediaForFrame(0)).toEqual([])
    })
    it("forgets what belonged to the previous page", async () => {
        await tab.process(intercepted("https://cdn.test/low/index.m3u8", "hls"), 0)
        tab.startDocument(150_000)
        expect(tab.getMediaForFrame(0)).toEqual([])
        vi.setSystemTime(160_000)
        await tab.process(intercepted("https://cdn.test/low/index.m3u8", "hls"), 0)
        expect(tab.getMediaForFrame(0)).toHaveLength(1)
    })
    it("drops playlists that finish loading after the tab was closed", async () => {
        const processing = tab.process(intercepted("https://cdn.test/low/index.m3u8", "hls"), 0)
        tab.close()
        await processing
        expect(tab.getMediaForFrame(0)).toEqual([])
        expect(onChanged).not.toHaveBeenCalled()
    })
    it("limits the memory used by endless video feeds", async () => {
        for (let i = 0; i < 80; i++) {
            await tab.process(intercepted(`https://cdn.test/${i}.mp4`, "http"), 0)
        }
        expect(tab.getMediaForFrame(0)).toHaveLength(50)
        expect(tab.findByUrl("https://cdn.test/79.mp4")).toBeDefined()
    })
    it("keeps the stream of a page that also loads many small files", async () => {
        await tab.process(intercepted("https://cdn.test/low/index.m3u8", "hls"), 0)
        for (let index = 0; index < 60; index++) {
            await tab.process(intercepted(`https://cdn.test/chunk${index}.mp4`, "http"), 0)
        }
        expect(tab.findByUrl("https://cdn.test/low/index.m3u8")).toBeDefined()
        expect(tab.getMediaForFrame(0)).toHaveLength(51)
    })
})
