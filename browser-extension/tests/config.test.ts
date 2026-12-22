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

    describe("list of file types", () => {
        // the default list of 1.0.0, which its settings page saved as soon as it was opened
        const OLD_DEFAULT = [
            "zip", "rar", "7z", "iso", "tar", "gz", "exe", "msi", "deb", "jar", "apk", "bin", "mp3", "aac", "pdf",
            "mp4", "3gp", "avi", "mkv", "wav", "mpeg", "srt",
        ]
        const boot = async (stored: Record<string, unknown>) => {
            fakeBrowser.storage.local.get.mockImplementation(async () => stored)
            const Configs = await import("~/configs/Config")
            await Configs.boot()
            return Configs
        }
        const getFileTypes = async (stored: Record<string, unknown>) =>
            (await boot(stored)).getLatestConfig().registeredFileTypes

        it("has the usual documents, sounds, videos and subtitles", async () => {
            expect(await getFileTypes({})).toEqual(expect.arrayContaining([
                ...OLD_DEFAULT, "pptx", "ppt", "docx", "doc", "xlsx", "xls", "epub", "csv", "vtt", "ipynb",
                "webm", "mov", "m4a", "ogg", "opus", "flac",
            ]))
        })
        it("follows the new default when 1.0.0 saved the old one", async () => {
            const Configs = await boot({registeredFileTypes: OLD_DEFAULT})
            expect(Configs.getLatestConfig().registeredFileTypes).toEqual(Configs.getDefaultConfig().registeredFileTypes)
        })
        it("keeps the types that the user added", async () => {
            const types = await getFileTypes({registeredFileTypes: [...OLD_DEFAULT, "psd", "docx"]})
            expect(types).toEqual(expect.arrayContaining(["psd", "docx", "vtt"]))
            expect(new Set(types).size).toBe(types.length)
        })
        it.each([[OLD_DEFAULT.filter(type => type !== "pdf")], [["zip"]], [[]]])(
            "leaves a list that the user shortened alone", async registeredFileTypes => {
                expect(await getFileTypes({registeredFileTypes})).toEqual(registeredFileTypes)
            })
        it("does not bring back the new types that the user removes", async () => {
            const Configs = await boot({registeredFileTypes: OLD_DEFAULT})
            const chosen = Configs.getLatestConfig().registeredFileTypes.filter(type => type !== "docx")
            fakeBrowser.storage.local.set.mockClear()
            await Configs.setConfigItem("registeredFileTypes", chosen)
            const [saved] = fakeBrowser.storage.local.set.mock.calls[0] as unknown as [Record<string, unknown>]
            fakeBrowser.storage.local.get.mockImplementation(async () => saved)
            fakeBrowser.storage.local.onChanged.emit()
            await vi.waitFor(() => expect(Configs.getLatestConfig().registeredFileTypes).toEqual(chosen))
        })
    })
})
