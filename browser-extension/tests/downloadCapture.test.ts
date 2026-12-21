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

function headers(type = "main_frame", requestId = "1", link = url) {
    const request = {type, requestId, method: "GET", url: link, tabId: 7}
    webRequest.onSendHeaders.emit(request)
    return Promise.all(webRequest.onHeadersReceived.emit({...request, statusCode: 200}))
}

function created(id = 17, link = url) {
    return Promise.all(downloads.onCreated.emit({id, url: link, startTime: new Date().toISOString()}))
}

async function start(firefox = false, fallback = true) {
    browser.storage.local.get.mockResolvedValue({allowPassDownloadIfAppNotRespond: fallback})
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

    it("lets Firefox continue after a refusal without sending a second request", async () => {
        await start(true)
        send.mockResolvedValueOnce(false)
        expect(await headers()).toEqual([{cancel: false}])
        await created()
        expect(send).toHaveBeenCalledTimes(1)
        expect(downloads.cancel).not.toHaveBeenCalled()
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
