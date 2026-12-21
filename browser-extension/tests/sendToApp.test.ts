import {beforeEach, describe, expect, it, vi} from "vitest";
import * as backend from "~/backend/Backend";
import {getHeadersForUrls, sendToApp} from "~/background/actions";
import {getLinksFromSelection} from "~/utils/LinkExtractor";
import {initializeOptions} from "~/contextmenus/ContextMenus";
import * as Configs from "~/configs/Config";
import {DownloadRequestItem} from "~/interfaces/DownloadRequestItem";
import * as Platform from "~/utils/platform/Platform";
import {fakeBrowser} from "./fakeBrowser";

// talk to the app and to pages through libraries that only load in a real extension
vi.mock("~/backend/Backend", () => ({addDownload: vi.fn(async () => true)}))
vi.mock("~/utils/DialogUtil", () => ({showAlertInCurrentTab: vi.fn()}))
vi.mock("webext-bridge/background", () => ({sendMessage: vi.fn()}))

// what automatic capture reads from the request of the browser
const CAPTURED: DownloadRequestItem = {
    link: "https://site.test/file.zip",
    downloadPage: "https://site.test/",
    headers: {Cookie: "session=secret", "User-Agent": "Test"},
    description: null,
    suggestedName: null,
    type: "http",
}

describe("downloads sent to the app", () => {
    const sendWith = async (settings: Record<string, unknown>) => {
        fakeBrowser.storage.local.get.mockResolvedValue(settings)
        await Platform.boot({getPlatformInfo: async () => ({os: "win", arch: "x86-64"})})
        await Configs.boot()
        fakeBrowser.storage.local.onChanged.emit()
        await new Promise(resolve => setTimeout(resolve))
        await sendToApp([CAPTURED], {})
        return vi.mocked(backend.addDownload).mock.calls[0][0]
    }

    beforeEach(() => vi.mocked(backend.addDownload).mockClear())

    it("keep the cookies that websites need", async () => {
        expect(await sendWith({sendHeaders: true})).toEqual([CAPTURED])
    })
    it("never contain cookies when the user turned them off", async () => {
        expect(await sendWith({sendHeaders: false})).toEqual([{...CAPTURED, headers: null}])
    })
    it("keeps only ordinary links in a mixed selection", () => {
        document.body.innerHTML = '<a href="https://youtu.be/Datload0001">video</a><a href="https://notyoutube.com/book.zip">book</a>'
        const selection = window.getSelection()!
        selection.selectAllChildren(document.body)
        expect(getLinksFromSelection(selection).map(item => item.link)).toEqual(["https://notyoutube.com/book.zip"])
    })
    it("filters context menu clicks before looking up cookies", async () => {
        await sendWith({sendHeaders: true})
        vi.clearAllMocks()
        initializeOptions()
        const click = (target: object) => Promise.all(fakeBrowser.contextMenus.onClicked.emit({
            menuItemId: "download-with-datload", pageUrl: CAPTURED.downloadPage, ...target,
        }, {id: 3}))
        await click({linkUrl: "https://www.youtube.com/watch?v=Datload0001"})
        await click({srcUrl: "https://video.googlevideo.com/file.mp4"})
        await click({linkUrl: CAPTURED.link, frameUrl: "https://youtube-nocookie.com/embed/Datload0001"})
        expect(fakeBrowser.cookies.getAll).not.toHaveBeenCalled()
        expect(backend.addDownload).not.toHaveBeenCalled()
        await click({linkUrl: CAPTURED.link})
        expect(fakeBrowser.cookies.getAll).toHaveBeenCalledWith({url: CAPTURED.link})
        expect(backend.addDownload).toHaveBeenCalledTimes(1)
    })
    it.each(["youtu.be", "www.youtu.be", "YouTube.com.", "m.youtube.com", "youtube-nocookie.com",
        "www.youtube-nocookie.com", "r2.googlevideo.com"])("excludes %s before cookies and dispatch", async host => {
        await sendWith({sendHeaders: true})
        vi.clearAllMocks()
        const link = `https://${host}/watch?v=Datload0001`
        expect(await getHeadersForUrls([link])).toEqual([null])
        expect(fakeBrowser.cookies.getAll).not.toHaveBeenCalled()
        expect(await sendToApp([{...CAPTURED, link}], {})).toBe(false)
        expect(backend.addDownload).not.toHaveBeenCalled()
        await sendToApp([{...CAPTURED, link}, CAPTURED], {})
        expect(vi.mocked(backend.addDownload).mock.calls[0][0]).toEqual([CAPTURED])
    })
})
