import {afterEach, beforeEach, describe, expect, it, vi} from "vitest";
import {DownloadResult} from "~/overlay/OverlayProtocol";
import {VideoButton} from "~/overlay/VideoButton";
import {DownloadOption} from "~/overlay/VideoSource";

const file: DownloadOption = {
    target: {kind: "direct", url: "https://cdn.test/a.mp4"}, kind: "file", title: null, details: ["4.0 MB"], isSilent: false,
}
const quality = (height: number, isSilent = false): DownloadOption => ({
    target: {kind: "media", id: `q${height}`}, kind: "stream", title: `${height}p`, details: ["2.5 Mb/s"], isSilent,
})

describe("VideoButton", () => {
    let download: ReturnType<typeof vi.fn<(option: DownloadOption) => Promise<DownloadResult>>>
    let button: VideoButton
    const trigger = () => button.element.querySelector<HTMLButtonElement>(".trigger")!
    const menu = () => button.element.querySelector<HTMLElement>("[role=menu]")!
    const items = () => [...button.element.querySelectorAll<HTMLButtonElement>("[role=menuitem]")]
    const message = () => button.element.querySelector<HTMLElement>("[role=status]")!
    const press = (element: Element, key: string) =>
        element.dispatchEvent(new KeyboardEvent("keydown", {key, bubbles: true, cancelable: true}))

    beforeEach(() => {
        vi.useFakeTimers()
        download = vi.fn(async () => ({ok: true}) as const)
        // the browser marks real clicks as trusted, jsdom cannot
        button = new VideoButton(download, () => true)
        document.body.replaceChildren(button.element)
    })
    afterEach(() => vi.useRealTimers())

    it("stays hidden until there is something to download", () => {
        expect(button.element.hidden).toBe(true)
        button.setOptions([file])
        button.moveTo({x: 100, y: 20}, 400)
        expect(button.element.hidden).toBe(false)
        expect(button.element.style.transform).toBe("translate(100px, 20px)")
        button.moveTo(null, 0)
        expect(button.element.hidden).toBe(true)
        button.moveTo({x: 100, y: 20}, 400)
        button.setOptions([])
        expect(button.element.hidden).toBe(true)
    })
    it.each(["protected", "live", "format", "notFound", "notStarted"] as const)(
        "stays visible on a video it cannot download and explains why: %s", async (reason) => {
            button.setUnavailable(reason)
            button.moveTo({x: 100, y: 20}, 400)
            expect(button.element.hidden).toBe(false)
            expect(button.element.classList.contains("unavailable")).toBe(true)
            expect(trigger().getAttribute("aria-label")).toBe("video_button_unavailable")
            expect(message().textContent).toBe("")
            trigger().click()
            expect(download).not.toHaveBeenCalled()
            expect(message().textContent).toBe(`video_unavailable_${reason}`)
            await vi.advanceTimersByTimeAsync(10_000)
            expect(message().textContent).toBe("")
        })
    it("becomes a download button as soon as the video can be downloaded", () => {
        button.setUnavailable("notFound")
        button.moveTo({x: 100, y: 20}, 400)
        trigger().click()
        button.setUnavailable(null)
        button.setOptions([file])
        expect(button.element.classList.contains("unavailable")).toBe(false)
        expect(message().textContent).toBe("")
        expect(trigger().getAttribute("aria-label")).toBe("video_button_download")
        trigger().click()
        expect(download).toHaveBeenCalledWith(file)
    })
    it("keeps the result of a download on screen when the video changes", async () => {
        button.setOptions([file])
        button.moveTo({x: 100, y: 20}, 400)
        trigger().click()
        await vi.advanceTimersByTimeAsync(0)
        button.setOptions([])
        button.setUnavailable("notStarted")
        expect(message().textContent).toBe("video_button_sent")
    })
    it("has a name for screen readers that says what a click does", () => {
        button.setOptions([file])
        expect(trigger().getAttribute("aria-label")).toBe("video_button_download")
        expect(trigger().hasAttribute("aria-haspopup")).toBe(false)
        button.setOptions([quality(720), quality(360)])
        expect(trigger().getAttribute("aria-label")).toBe("video_button_choose")
        expect(trigger().getAttribute("aria-haspopup")).toBe("menu")
        expect(trigger().getAttribute("aria-expanded")).toBe("false")
    })
    it("downloads at once when there is one choice, and says when it is done", async () => {
        button.setOptions([file])
        trigger().click()
        expect(download).toHaveBeenCalledWith(file)
        expect(message().textContent).toBe("video_button_sending")
        await vi.advanceTimersByTimeAsync(0)
        expect(message().textContent).toBe("video_button_sent")
        await vi.advanceTimersByTimeAsync(5_000)
        expect(message().textContent).toBe("")
    })
    it("sends a video once when it is clicked twice", () => {
        download.mockReturnValue(new Promise(() => undefined))
        button.setOptions([file])
        trigger().click()
        trigger().click()
        expect(download).toHaveBeenCalledTimes(1)
        expect(trigger().getAttribute("aria-disabled")).toBe("true")
    })
    it("opens a menu of qualities and sends the chosen one", async () => {
        button.setOptions([quality(720), quality(360)])
        trigger().click()
        expect(menu().hidden).toBe(false)
        expect(trigger().getAttribute("aria-expanded")).toBe("true")
        expect(items().map(i => i.textContent)).toEqual(["720p2.5 Mb/s", "360p2.5 Mb/s"])
        items()[1].click()
        expect(download).toHaveBeenCalledWith(expect.objectContaining({title: "360p"}))
        expect(menu().hidden).toBe(true)
        await vi.advanceTimersByTimeAsync(0)
    })
    it("asks before sending a stream without its sound", () => {
        button.setOptions([quality(720, true)])
        trigger().click()
        expect(download).not.toHaveBeenCalled()
        expect(items()[0].textContent).toContain("video_menu_no_sound")
    })
    it("can be used with the keyboard", () => {
        button.setOptions([quality(1080), quality(720), quality(360)])
        trigger().click()
        expect(document.activeElement).toBe(items()[0])
        press(items()[0], "ArrowDown")
        expect(document.activeElement).toBe(items()[1])
        press(items()[1], "End")
        expect(document.activeElement).toBe(items()[2])
        press(items()[2], "ArrowDown")
        expect(document.activeElement).toBe(items()[0])
        press(items()[0], "ArrowUp")
        expect(document.activeElement).toBe(items()[2])
        press(items()[2], "Home")
        expect(document.activeElement).toBe(items()[0])
        press(items()[0], "Escape")
        expect(menu().hidden).toBe(true)
        expect(document.activeElement).toBe(trigger())
    })
    it("closes the menu when the user clicks elsewhere or presses Tab", () => {
        button.setOptions([quality(720), quality(360)])
        trigger().click()
        button.closeMenu()
        expect(menu().hidden).toBe(true)
        trigger().click()
        press(items()[0], "Tab")
        expect(menu().hidden).toBe(true)
    })
    it("keeps the menu open on the same choice when the names of the qualities arrive", () => {
        const unnamed = (height: number): DownloadOption => ({...quality(height), title: null})
        button.setOptions([unnamed(360), unnamed(720)])
        trigger().click()
        items()[1].focus()
        button.setOptions([quality(720), quality(360)])
        expect(menu().hidden).toBe(false)
        expect(trigger().getAttribute("aria-expanded")).toBe("true")
        expect(items().map(i => i.textContent?.slice(0, 4))).toEqual(["720p", "360p"])
        expect(document.activeElement).toBe(items()[0])
    })
    it("closes the menu when there is nothing left to choose", () => {
        button.setOptions([quality(720), quality(360)])
        trigger().click()
        button.setOptions([quality(720)])
        expect(menu().hidden).toBe(true)
    })
    it("keeps the open menu, and the focus, when nothing changed", () => {
        button.setOptions([quality(720), quality(360)])
        trigger().click()
        const [first] = items()
        button.setOptions([quality(720), quality(360)])
        expect(items()[0]).toBe(first)
        expect(menu().hidden).toBe(false)
    })
    it.each(["unreachable", "rejected", "gone", "reload"] as const)("explains the error '%s' and allows another try", async (error) => {
        download.mockResolvedValueOnce({ok: false, error})
        button.setOptions([file])
        trigger().click()
        await vi.advanceTimersByTimeAsync(0)
        expect(message().textContent).toBe(`video_button_error_${error}`)
        trigger().click()
        expect(download).toHaveBeenCalledTimes(2)
        await vi.advanceTimersByTimeAsync(0)
    })
    it("opens the menu where there is room for it", () => {
        const layoutAt = (y: number, viewportHeight: number) => {
            button.moveTo({x: 300, y}, viewportHeight)
            return [button.element.classList.contains("menu-above"), button.element.style.getPropertyValue("--menu-height")]
        }
        expect(layoutAt(62, 800)).toEqual([false, "674px"])
        // the video is at the bottom of the window
        expect(layoutAt(700, 800)).toEqual([true, "684px"])
        // a small player alone in its frame
        expect(layoutAt(12, 90)).toEqual([false, "60px"])
    })
    it("never shows page data as HTML", () => {
        button.setOptions([{...quality(720), title: "<img src=x onerror=alert(1)>"}, quality(360)])
        trigger().click()
        expect(button.element.querySelector("img")).toBeNull()
    })
    it("ignores clicks made by the page", () => {
        const strict = new VideoButton(download)
        strict.setOptions([file])
        strict.element.querySelector<HTMLButtonElement>(".trigger")!.click()
        expect(download).not.toHaveBeenCalled()
    })
    it("fades while the video plays", () => {
        button.setIdle(true)
        expect(button.element.classList.contains("idle")).toBe(true)
        button.setIdle(false)
        expect(button.element.classList.contains("idle")).toBe(false)
    })
})
