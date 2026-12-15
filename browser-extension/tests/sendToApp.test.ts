import {beforeEach, describe, expect, it, vi} from "vitest";
import * as backend from "~/backend/Backend";
import {sendToApp} from "~/background/actions";
import * as Configs from "~/configs/Config";
import {DownloadRequestItem} from "~/interfaces/DownloadRequestItem";
import * as Platform from "~/utils/platform/Platform";
import {fakeBrowser} from "./fakeBrowser";

// talk to the app and to pages through libraries that only load in a real extension
vi.mock("~/backend/Backend", () => ({addDownload: vi.fn(async () => true)}))
vi.mock("~/utils/DialogUtil", () => ({showAlertInCurrentTab: vi.fn()}))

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
})
