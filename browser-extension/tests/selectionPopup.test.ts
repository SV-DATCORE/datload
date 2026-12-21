import {afterEach, beforeEach, describe, expect, it, vi} from "vitest";
import {closeAddDownloadPopupUi, setOnPopupClicked, showAddDownloadPopupUi} from "~/popup/selection/SelectionPopup";

describe("button on selected links", () => {
    const onClicked = vi.fn()
    const press = (selector: string) => {
        const popup = document.querySelector(".datload-selection-popup")
        popup?.shadowRoot?.querySelector(selector)?.dispatchEvent(new MouseEvent("mousedown", {bubbles: true}))
    }

    beforeEach(() => {
        onClicked.mockReset()
        setOnPopupClicked(onClicked)
    })
    afterEach(() => closeAddDownloadPopupUi())

    it("sends the links when the user clicks, then goes away", () => {
        showAddDownloadPopupUi({x: 10, y: 10}, () => true)
        press(".download-btn")
        expect(onClicked).toHaveBeenCalledTimes(1)
        expect(document.querySelector(".datload-selection-popup")).toBeNull()
    })
    it("ignores clicks made by the page", () => {
        showAddDownloadPopupUi({x: 10, y: 10})
        press(".download-btn")
        expect(onClicked).not.toHaveBeenCalled()
    })
    it("can be closed without downloading", () => {
        showAddDownloadPopupUi({x: 10, y: 10}, () => true)
        press(".close-btn")
        expect(onClicked).not.toHaveBeenCalled()
        expect(document.querySelector(".datload-selection-popup")).toBeNull()
    })
    it("renders localized text as plain text without HTML injection", async () => {
        const browser = (await import("webextension-polyfill")).default
        const spy = vi.spyOn(browser.i18n, "getMessage").mockReturnValueOnce('<img src=x onerror="boom">')
        try {
            showAddDownloadPopupUi({x: 10, y: 10}, () => true)
            const shadow = document.querySelector(".datload-selection-popup")?.shadowRoot
            expect(shadow?.querySelector("img")).toBeNull()
            expect(shadow?.querySelector(".download-btn span")?.textContent).toBe('<img src=x onerror="boom">')
        } finally {
            spy.mockRestore()
        }
    })
})
