import {afterEach, beforeEach, describe, expect, it, vi} from "vitest";
import {createAddDownloadDeeplink} from "~/backend/DeeplinkUrl";
import DeeplinkPageEntry from "~/deeplinkpage/DeeplinkPage";
import {AddDownloadRequest} from "~/interfaces/AddDownloadRequest";
import {defaultDownloadRequestOptions} from "~/interfaces/DownloadRequestOptions";
import * as Platform from "~/utils/platform/Platform";
import {fakeBrowser} from "./fakeBrowser";

const HEADERS = {cookie: "session=secret", Authorization: "Bearer secret", "User-Agent": "Test", Referer: "https://site.test/"}

function createRequest(headers: Record<string, string> | null): AddDownloadRequest {
    return {
        requestId: "1",
        items: [{
            link: "https://site.test/a.zip", downloadPage: null, headers, description: null, suggestedName: null, type: "http",
        }],
        options: defaultDownloadRequestOptions,
    }
}

const readLink = (link: string): AddDownloadRequest => JSON.parse(new URL(link).searchParams.get("data")!)

describe("datload:// link", () => {
    const useSystem = (os: "win" | "android") => {
        fakeBrowser.runtime.getPlatformInfo.mockResolvedValue({os, arch: "x86-64"})
        return Platform.boot({getPlatformInfo: async () => ({os, arch: "x86-64"})})
    }
    afterEach(() => fakeBrowser.runtime.getPlatformInfo.mockReset())

    it("leaves the sign-in out on a computer, where other programs can read it", async () => {
        await useSystem("win")
        const request = createRequest(HEADERS)
        const link = createAddDownloadDeeplink(request)
        expect(decodeURIComponent(link)).not.toContain("secret")
        expect(readLink(link)).toEqual(createRequest({"User-Agent": "Test", Referer: "https://site.test/"}))
        expect(request).toEqual(createRequest(HEADERS))
    })
    it("keeps it on a phone, where the link is the usual way to send a download", async () => {
        await useSystem("android")
        expect(readLink(createAddDownloadDeeplink(createRequest(HEADERS)))).toEqual(createRequest(HEADERS))
    })

    describe("choice page", () => {
        beforeEach(() => {
            document.body.innerHTML = '<div id="app"></div>'
            fakeBrowser.storage.local.get.mockImplementation(async () => ({}))
        })
        afterEach(() => sessionStorage.clear())

        it.each([
            ["win", HEADERS, true],
            ["win", {"User-Agent": "Test"}, false],
            ["win", null, false],
            ["android", HEADERS, false],
        ] as const)("on %s with %o, tells about the missing sign-in: %s", async (os, headers, isTold) => {
            await useSystem(os)
            sessionStorage.setItem("deeplink:1", JSON.stringify(createRequest(headers)))
            history.replaceState(null, "", "?key=deeplink%3A1")
            await DeeplinkPageEntry.create().start()
            await vi.waitFor(() => expect(document.querySelector("a.btn")?.getAttribute("href")).toMatch(/^datload:/))
            expect(document.body.textContent!.includes("deeplink_page_sign_in_note")).toBe(isTold)
        })
    })
})
