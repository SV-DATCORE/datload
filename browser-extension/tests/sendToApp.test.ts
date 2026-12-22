import {afterEach, beforeEach, describe, expect, it, vi} from "vitest";
import * as backend from "~/backend/Backend";
import {NetworkError} from "~/backend/BackendError";
import {addDownload, getHeadersForUrls, sendToApp} from "~/background/actions";
import {showAlertInCurrentTab} from "~/utils/DialogUtil";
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
    it("reads the cookies of the window where the link was clicked", async () => {
        await sendWith({sendHeaders: true})
        vi.clearAllMocks()
        fakeBrowser.contextMenus.onClicked.clear()
        initializeOptions()
        await Promise.all(fakeBrowser.contextMenus.onClicked.emit(
            {menuItemId: "download-with-datload", pageUrl: CAPTURED.downloadPage, linkUrl: CAPTURED.link},
            {id: 3, incognito: true, cookieStoreId: "firefox-private"}))
        expect(fakeBrowser.cookies.getAll).toHaveBeenCalledWith({url: CAPTURED.link, storeId: "firefox-private"})
    })
    it("tells about a closed app in the tab where the download was asked", async () => {
        await sendWith({sendHeaders: true})
        vi.mocked(backend.addDownload).mockRejectedValueOnce(new NetworkError())
        expect(await addDownload([CAPTURED], {tabId: 9})).toBe(false)
        expect(showAlertInCurrentTab).toHaveBeenCalledWith("connection_error_network_error", 9)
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

describe("cookies of a tab", () => {
    const TAB = 5
    const getHeaders = async () => (await getHeadersForUrls([CAPTURED.link], TAB))[0]

    beforeEach(() => {
        vi.clearAllMocks()
        fakeBrowser.cookies.getAll.mockResolvedValue([{name: "a", value: "1"}, {name: "b", value: "2"}])
        fakeBrowser.cookies.getAllCookieStores.mockResolvedValue([{id: "0", tabIds: [1]}, {id: "1", tabIds: [TAB]}])
    })
    afterEach(() => {
        fakeBrowser.cookies.getAll.mockReset()
        fakeBrowser.cookies.getAllCookieStores.mockReset()
        fakeBrowser.tabs.get.mockReset()
    })

    it.each([
        ["an ordinary tab of Chrome", {incognito: false}, undefined],
        ["an incognito tab of Chrome", {incognito: true}, "1"],
        ["an ordinary tab of Firefox", {incognito: false, cookieStoreId: "firefox-default"}, undefined],
        ["a private tab of Firefox", {incognito: true, cookieStoreId: "firefox-private"}, "firefox-private"],
        ["a container of Firefox", {incognito: false, cookieStoreId: "firefox-container-2"}, "firefox-container-2"],
    ])("come from the store of %s", async (_, tab, storeId) => {
        fakeBrowser.tabs.get.mockResolvedValueOnce({id: TAB, ...tab})
        expect(await getHeaders()).toMatchObject({Cookie: "a=1; b=2"})
        expect(fakeBrowser.cookies.getAll).toHaveBeenCalledWith({url: CAPTURED.link, storeId})
    })
    it.each([
        ["the store of a private tab is unknown", () => {
            fakeBrowser.tabs.get.mockResolvedValueOnce({id: TAB, incognito: true})
            fakeBrowser.cookies.getAllCookieStores.mockResolvedValueOnce([{id: "0", tabIds: [1]}])
        }],
        ["the tab is gone", () => {
            fakeBrowser.tabs.get.mockRejectedValueOnce(new Error("No tab with id: 5"))
        }],
    ])("are left out when %s", async (_, prepare) => {
        prepare()
        const headers = await getHeaders()
        expect(headers).toHaveProperty("User-Agent")
        expect(headers).not.toHaveProperty("Cookie")
        expect(fakeBrowser.cookies.getAll).not.toHaveBeenCalled()
    })
    it("are not sent as an empty header when there are none", async () => {
        fakeBrowser.tabs.get.mockResolvedValueOnce({id: TAB, incognito: false})
        fakeBrowser.cookies.getAll.mockResolvedValueOnce([])
        expect(await getHeaders()).not.toHaveProperty("Cookie")
    })
})
