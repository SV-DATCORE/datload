import {beforeEach, describe, expect, it, vi} from "vitest";
import OptionUiEntry from "~/optionsui/OptionUi";
import * as Configs from "~/configs/Config";
import {fakeBrowser} from "./fakeBrowser";

vi.mock("webext-bridge/options", () => ({sendMessage: vi.fn()}))

const getTextarea = () => vi.waitFor(() => {
    const textarea = document.querySelector("textarea")
    expect(textarea).not.toBeNull()
    return textarea!
})
const savedKeys = () => fakeBrowser.storage.local.set.mock.calls.flatMap((call: unknown[]) => Object.keys(call[0] as object))

describe("settings page", () => {
    beforeEach(() => {
        document.body.innerHTML = '<div id="app"></div>'
        fakeBrowser.storage.local.set.mockClear()
    })

    it("only saves the file types when the user changes them", async () => {
        await OptionUiEntry.create().start()
        const textarea = await getTextarea()
        expect(textarea.value.split(" ")).toEqual(Configs.getDefaultConfig().registeredFileTypes)
        // the list of ignored websites is saved by the same step of the page
        await vi.waitFor(() => expect(savedKeys()).toContain("blacklistedUrls"))
        expect(savedKeys()).not.toContain("registeredFileTypes")

        // React only notices the changes made through the original setter
        Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, "value")!.set!.call(textarea, "zip psd")
        textarea.dispatchEvent(new Event("input", {bubbles: true}))
        await vi.waitFor(() => expect(fakeBrowser.storage.local.set)
            .toHaveBeenCalledWith(expect.objectContaining({registeredFileTypes: ["zip", "psd"]})))
    })
})
