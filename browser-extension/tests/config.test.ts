import {beforeEach, describe, expect, it, vi} from "vitest";

describe("settings", () => {
    let fakeBrowser: typeof import("./fakeBrowser").fakeBrowser

    beforeEach(async () => {
        // the settings are read once for each extension start
        vi.resetModules()
        fakeBrowser = (await import("webextension-polyfill")).default as unknown as typeof fakeBrowser
        fakeBrowser.storage.local.onChanged.clear()
        const Platform = await import("~/utils/platform/Platform")
        await Platform.boot({getPlatformInfo: async () => ({os: "win", arch: "x86-64"})})
    })

    it("notices a change made while the extension starts", async () => {
        const Configs = await import("~/configs/Config")
        let stored = {port: 15151}
        fakeBrowser.storage.local.get.mockImplementation(async () => {
            const answer = stored
            if (stored.port === 15151) {
                // the user saves another port just after this first reading
                stored = {port: 20000}
                fakeBrowser.storage.local.onChanged.emit()
            }
            return answer
        })
        await Configs.boot()
        await vi.waitFor(() => expect(Configs.getLatestConfig().port).toBe(20000))
    })
    it("replaces each invalid setting by its default value, and keeps the others", async () => {
        const Configs = await import("~/configs/Config")
        fakeBrowser.storage.local.get.mockImplementation(async () => ({port: 80, videoButtonEnabled: "yes", sendHeaders: false}))
        await Configs.boot()
        expect(Configs.getLatestConfig()).toMatchObject({port: 15151, videoButtonEnabled: true, sendHeaders: false})
    })
})
