import {beforeEach, describe, expect, it, vi} from "vitest"
import {fakeBrowser as browser} from "./fakeBrowser"
import {Manifest3DownloadLinkInterceptor} from "~/linkgrabber/Manifest3DownloadLinkInterceptor"
import {Manifest2DownloadLinkInterceptor} from "~/linkgrabber/Manifest2DownloadLinkInterceptor"
import * as backend from "~/backend/Backend"
import * as Configs from "~/configs/Config"
import * as Platform from "~/utils/platform/Platform"

vi.mock("~/backend/Backend", () => ({addDownload: vi.fn(async () => true)}))
vi.mock("~/utils/DialogUtil", () => ({showAlertInCurrentTab: vi.fn()}))

const send = vi.mocked(backend.addDownload)
const url = "https://files.test/book.zip"
const {downloads, webRequest} = browser

function headers(type = "main_frame", requestId = "1", link = url, response: Record<string, string> = {}) {
    const request = {type, requestId, method: "GET", url: link, tabId: 7}
    webRequest.onSendHeaders.emit(request)
    const responseHeaders = Object.entries(response).map(([name, value]) => ({name, value}))
    return Promise.all(webRequest.onHeadersReceived.emit({...request, statusCode: 200, responseHeaders}))
}

function created(id = 17, link = url, details: object = {}) {
    return Promise.all(downloads.onCreated.emit({id, url: link, startTime: new Date().toISOString(), ...details}))
}

/**
 * Chrome keeps the request of a paused download. Firefox cancels it, and cannot resume
 * when the server does not support it.
 */
function fakePause(firefox: boolean) {
    downloads.pause.mockImplementation(async id => {
        if (firefox) await downloads.cancel(id)
    })
    downloads.resume.mockImplementation(async id => {
        if (firefox) throw new Error(`Download with id ${id} cannot be resumed`)
    })
}

async function start(firefox = false, fallback = true, settings: object = {}) {
    fakePause(firefox)
    browser.storage.local.get.mockResolvedValue({allowPassDownloadIfAppNotRespond: fallback, ...settings})
    await Platform.boot({getPlatformInfo: async () => ({os: "win", arch: "x86-64"})})
    await Configs.boot()
    browser.storage.local.onChanged.emit()
    await new Promise(resolve => setTimeout(resolve))
    const interceptor = firefox ? new Manifest2DownloadLinkInterceptor() : new Manifest3DownloadLinkInterceptor()
    interceptor.redirectDownloadsToExtension()
}

describe("automatic download capture", () => {
    beforeEach(() => {
        vi.clearAllMocks()
        Object.values(webRequest).forEach(event => event.clear())
        downloads.onCreated.clear()
        browser.tabs.onCreated.clear()
        browser.tabs.onUpdated.clear()
        browser.tabs.onRemoved.clear()
    })

    it.each([true, false])("waits for Datload before deciding whether to cancel, accepted=%s", async accepted => {
        await start()
        let reply!: (value: boolean) => void
        send.mockReturnValueOnce(new Promise(resolve => { reply = resolve }))
        const pending = headers()
        const download = created()
        await Promise.resolve()
        expect(downloads.cancel).not.toHaveBeenCalled()
        reply(accepted)
        await Promise.all([pending, download])
        expect(send).toHaveBeenCalledTimes(1)
        expect(downloads.cancel).toHaveBeenCalledTimes(accepted ? 1 : 0)
        expect(downloads.erase).toHaveBeenCalledTimes(accepted ? 1 : 0)
        if (!accepted) expect(downloads.resume.mock.calls).toEqual(downloads.pause.mock.calls)
    })

    it.each(["main_frame", "xmlhttprequest"])("keeps the original file on a failed %s request", async type => {
        await start()
        send.mockRejectedValueOnce(new Error("offline"))
        await headers(type)
        await created()
        expect(send).toHaveBeenCalledTimes(1)
        expect(downloads.cancel).not.toHaveBeenCalled()
        expect(downloads.erase).not.toHaveBeenCalled()
    })

    it("does not reuse acceptance for another download of the same URL", async () => {
        await start()
        await headers()
        await created()
        send.mockResolvedValueOnce(false)
        await headers("main_frame", "2")
        await created(18)
        expect(downloads.cancel.mock.calls).toEqual([[17]])
        expect(send).toHaveBeenCalledTimes(2)
    })

    it("honours the explicit setting to disable browser fallback", async () => {
        await start(false, false)
        send.mockResolvedValueOnce(false)
        await headers()
        await created()
        expect(downloads.cancel).toHaveBeenCalledWith(17)
    })

    it("resumes the paused download even if the app never replies", async () => {
        await start()
        vi.useFakeTimers()
        try {
            send.mockReturnValueOnce(new Promise(() => {}))
            const pending = Promise.all([headers(), created()])
            await vi.advanceTimersByTimeAsync(20_000)
            await pending
            expect(downloads.pause).toHaveBeenCalledWith(17)
            expect(downloads.resume).toHaveBeenCalledWith(17)
            expect(downloads.cancel).not.toHaveBeenCalled()
        } finally {
            vi.useRealTimers()
        }
    })

    it("leaves a user-paused file paused on refusal", async () => {
        await start()
        send.mockResolvedValueOnce(false)
        await headers()
        await Promise.all(downloads.onCreated.emit({id: 17, url, paused: true}))
        expect(downloads.pause).not.toHaveBeenCalled()
        expect(downloads.resume).not.toHaveBeenCalled()
        expect(downloads.cancel).not.toHaveBeenCalled()
    })

    it.each([
        ["refuses", async () => false],
        ["is closed", async () => { throw new Error("offline") }],
    ])("lets Firefox continue when Datload %s, without sending a second request", async (_, answer) => {
        await start(true)
        send.mockImplementationOnce(answer)
        expect(await headers()).toEqual([{cancel: false}])
        await created()
        expect(send).toHaveBeenCalledTimes(1)
        expect(downloads.pause).not.toHaveBeenCalled()
        expect(downloads.cancel).not.toHaveBeenCalled()
    })

    it.each([true, false])("leaves a download of Firefox running until Datload accepts it, accepted=%s", async accepted => {
        await start(true)
        let reply!: (value: boolean) => void
        send.mockReturnValueOnce(new Promise(resolve => { reply = resolve }))
        // only the downloads that do not come from a click on a link are captured after they start
        await headers("xmlhttprequest")
        const download = created()
        await vi.waitFor(() => expect(send).toHaveBeenCalledTimes(1))
        expect(downloads.cancel).not.toHaveBeenCalled()
        reply(accepted)
        await download
        expect(downloads.pause).not.toHaveBeenCalled()
        expect(downloads.cancel.mock.calls).toEqual(accepted ? [[17]] : [])
        expect(downloads.erase).toHaveBeenCalledTimes(accepted ? 1 : 0)
    })

    it.each([
        ["refuses a small file whose size only the server gives", true, "main_frame", -1, "1000", 0],
        ["takes a large file whose size only the server gives", true, "xmlhttprequest", -1, "5000000", 1],
        ["refuses a small file whose size only the browser gives", false, "xmlhttprequest", 1000, undefined, 0],
        ["takes a file of unknown size", false, "xmlhttprequest", 0, undefined, 1],
        ["takes a file of unknown size in Firefox", true, "xmlhttprequest", -1, undefined, 1],
    ])("with a minimum size, %s", async (_, firefox, type, fileSize, contentLength, sent) => {
        await start(firefox, true, {captureFileSizeMinimumKb: 100})
        await headers(type, "1", url, contentLength === undefined ? {} : {"Content-Length": contentLength})
        await created(17, url, {fileSize, totalBytes: fileSize})
        expect(send).toHaveBeenCalledTimes(sent)
    })

    it.each(["main_frame", "xmlhttprequest"])("captures a %s file whose name does not fit in Latin-1", async type => {
        await start()
        const link = "https://files.test/get?id=1"
        await headers(type, "1", link, {"Content-Disposition": 'attachment; filename="L’économie.pdf"'})
        await created(17, link)
        expect(send).toHaveBeenCalledTimes(1)
        expect(downloads.cancel).toHaveBeenCalledWith(17)
    })

    it("does not take over YouTube downloads or read their cookies", async () => {
        await start(false, false)
        const link = "https://r1.googlevideo.com/video.mp4"
        await headers("main_frame", "1", link)
        await created(17, link)
        expect(send).not.toHaveBeenCalled()
        expect(browser.cookies.getAll).not.toHaveBeenCalled()
        expect(downloads.cancel).not.toHaveBeenCalled()
    })
})
