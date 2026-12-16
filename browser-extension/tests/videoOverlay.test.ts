import {afterEach, beforeEach, describe, expect, it, vi} from "vitest";
import {createOverlayHost, OverlayHost} from "~/overlay/OverlayHost";
import {OverlayClient} from "~/overlay/OverlayClient";
import {OverlayMedia, OverlayState} from "~/overlay/OverlayProtocol";
import {VideoOverlay} from "~/overlay/VideoOverlay";

const stream: OverlayMedia = {
    id: "s", type: "hls", sourceUrls: ["https://cdn.test/s.m3u8"], durationSeconds: 60, height: 720,
    detectedAt: Date.now(), isSilent: false,
}

interface FakeVideo {
    src: string
    duration?: number
    paused?: boolean
    mediaKeys?: object | null
    srcObject?: object | null
    rect?: Partial<DOMRect>
}

function createVideo(fake: FakeVideo): HTMLVideoElement {
    const video = document.createElement("video")
    const rect = {left: 100, top: 50, width: 640, height: 360, ...fake.rect}
    video.getBoundingClientRect = () => ({
        ...rect, right: rect.left + rect.width, bottom: rect.top + rect.height,
    } as DOMRect)
    const state = {paused: true, mediaKeys: null, srcObject: null, duration: NaN, ...fake, currentSrc: fake.src}
    for (const key of ["currentSrc", "duration", "paused", "mediaKeys", "srcObject"] as const) {
        Object.defineProperty(video, key, {configurable: true, get: () => state[key]})
    }
    return video
}

describe("VideoOverlay", () => {
    let host: OverlayHost
    let overlay: VideoOverlay
    let state: OverlayState | null
    let onStateChanged: () => void
    let isConnected: boolean
    const getState = vi.fn(async () => state)
    const client = {
        getState,
        isConnected: () => isConnected,
        download: vi.fn(async () => ({ok: true}) as const),
        listen: (listener: () => void) => { onStateChanged = listener },
    } as unknown as OverlayClient
    const buttons = () => [...host.root.querySelectorAll<HTMLElement>(".video")].filter(button => !button.hidden)
    const isUnavailable = (button: HTMLElement) => button.classList.contains("unavailable")
    const settle = () => vi.advanceTimersByTimeAsync(1_100)

    beforeEach(() => {
        vi.useFakeTimers()
        document.body.replaceChildren()
        getState.mockClear()
        state = {enabled: true, media: []}
        isConnected = true
        host = createOverlayHost("open")
        overlay = new VideoOverlay(client, host)
    })
    afterEach(() => {
        overlay.stop()
        vi.useRealTimers()
    })

    it("adds nothing to a page without video", async () => {
        overlay.start()
        await settle()
        expect(host.element.isConnected).toBe(false)
    })
    it("puts a button on each video that can be downloaded", async () => {
        document.body.append(createVideo({src: "https://cdn.test/a.mp4"}), createVideo({src: "https://cdn.test/b.mp4"}))
        overlay.start()
        await settle()
        expect(buttons().map(b => b.style.transform)).toEqual(["translate(728px, 62px)", "translate(728px, 62px)"])
    })
    it("also puts a button on protected videos and empty players, to explain why", async () => {
        document.body.append(createVideo({src: "https://cdn.test/a.mp4", mediaKeys: {}}), createVideo({src: ""}))
        overlay.start()
        await vi.advanceTimersByTimeAsync(7_000)
        expect(buttons().map(isUnavailable)).toEqual([true, true])
    })
    it("leaves cameras and video calls alone", async () => {
        document.body.append(createVideo({src: "https://cdn.test/a.mp4", srcObject: {}}))
        overlay.start()
        await settle()
        expect(buttons()).toEqual([])
    })
    it("leaves the empty places of a video call alone, also when the call ends", async () => {
        const fake = {src: "", srcObject: {} as object | null}
        const person = createVideo(fake)
        Object.defineProperty(person, "srcObject", {configurable: true, get: () => fake.srcObject})
        document.body.append(person, createVideo({src: ""}))
        overlay.start()
        await vi.advanceTimersByTimeAsync(7_000)
        expect(buttons()).toEqual([])
        fake.srcObject = null
        await vi.advanceTimersByTimeAsync(7_000)
        expect(buttons()).toEqual([])
    })
    it("follows players that work in the background of the page", async () => {
        class FakeHandle {}
        vi.stubGlobal("MediaSourceHandle", FakeHandle)
        document.body.append(createVideo({src: "", srcObject: new FakeHandle(), duration: 60}))
        state = {enabled: true, media: [stream]}
        overlay.start()
        await settle()
        vi.unstubAllGlobals()
        expect(buttons().map(isUnavailable)).toEqual([false])
    })
    it("does not trust a video that announced a protection before its keys", async () => {
        const video = createVideo({src: "https://cdn.test/a.mp4"})
        document.body.append(video)
        overlay.start()
        video.dispatchEvent(new Event("encrypted"))
        await settle()
        expect(buttons().map(isUnavailable)).toEqual([true])
    })
    it("looks again when the background sees a video that the page did not announce", async () => {
        const player = document.createElement("my-player")
        document.body.append(player)
        overlay.start()
        await settle()
        // creating a shadow root is not a mutation that can be observed
        player.attachShadow({mode: "open"}).append(createVideo({src: "https://cdn.test/a.mp4"}))
        await settle()
        expect(buttons()).toHaveLength(0)
        onStateChanged()
        await settle()
        expect(buttons()).toHaveLength(1)
    })
    it("finds videos added later, also inside web components", async () => {
        overlay.start()
        await settle()
        const player = document.createElement("my-player")
        const shadow = player.attachShadow({mode: "open"})
        document.body.append(player)
        await settle()
        shadow.append(createVideo({src: "https://cdn.test/a.mp4"}))
        await settle()
        expect(buttons()).toHaveLength(1)
    })
    it("removes the button with its video", async () => {
        const video = createVideo({src: "https://cdn.test/a.mp4"})
        document.body.append(video)
        overlay.start()
        await settle()
        video.remove()
        await settle()
        expect(buttons()).toEqual([])
        expect(host.element.isConnected).toBe(false)
    })
    it("shows the button of a stream when the background finds it", async () => {
        overlay.start()
        await settle()
        document.body.append(createVideo({src: "blob:https://site.test/1", duration: 60}))
        await settle()
        expect(buttons()).toEqual([])
        state = {enabled: true, media: [stream]}
        onStateChanged()
        await settle()
        expect(buttons().map(isUnavailable)).toEqual([false])
    })
    it("waits a little before it says that a stream was not found", async () => {
        overlay.start()
        await settle()
        document.body.append(createVideo({src: "blob:https://site.test/1", duration: 60}))
        await vi.advanceTimersByTimeAsync(3_000)
        expect(buttons()).toEqual([])
        await vi.advanceTimersByTimeAsync(5_000)
        expect(buttons().map(isUnavailable)).toEqual([true])
    })
    it("shows nothing when the button is turned off or the site ignored", async () => {
        state = {enabled: false, media: []}
        document.body.append(createVideo({src: "https://cdn.test/a.mp4"}))
        overlay.start()
        await settle()
        expect(buttons()).toEqual([])
    })
    it("shows nothing before the background answers", async () => {
        state = null
        document.body.append(createVideo({src: "https://cdn.test/a.mp4"}))
        overlay.start()
        await settle()
        expect(buttons()).toEqual([])
    })
    it("stays out of the way in full screen", async () => {
        document.body.append(createVideo({src: "https://cdn.test/a.mp4"}))
        overlay.start()
        await settle()
        Object.defineProperty(document, "fullscreenElement", {configurable: true, value: document.body})
        document.dispatchEvent(new Event("fullscreenchange"))
        await settle()
        expect(buttons()).toEqual([])
        Object.defineProperty(document, "fullscreenElement", {configurable: true, value: null})
        await settle()
        expect(buttons()).toHaveLength(1)
    })
    it("fades while the video plays and comes back with the pointer", async () => {
        document.body.append(createVideo({src: "https://cdn.test/a.mp4", paused: false}))
        overlay.start()
        await vi.advanceTimersByTimeAsync(5_000)
        expect(buttons()[0].classList.contains("idle")).toBe(true)
        window.dispatchEvent(new MouseEvent("pointermove", {clientX: 300, clientY: 200}))
        await vi.advanceTimersByTimeAsync(50)
        expect(buttons()[0].classList.contains("idle")).toBe(false)
    })
    it("comes back when the page removes it", async () => {
        document.body.append(createVideo({src: "https://cdn.test/a.mp4"}))
        overlay.start()
        await settle()
        host.element.remove()
        await settle()
        expect(host.element.isConnected).toBe(true)
    })
    it("leaves the page when the extension was updated", async () => {
        document.body.append(createVideo({src: "https://cdn.test/a.mp4"}))
        overlay.start()
        await settle()
        isConnected = false
        await settle()
        expect(host.element.isConnected).toBe(false)
        expect(vi.getTimerCount()).toBe(0)
        document.body.append(createVideo({src: "https://cdn.test/b.mp4"}))
        onStateChanged()
        await settle()
        expect(host.element.isConnected).toBe(false)
    })
    it("does not search the page again when only texts change", async () => {
        const clock = document.createElement("p")
        document.body.append(clock)
        overlay.start()
        await settle()
        const search = vi.spyOn(document, "querySelectorAll")
        clock.textContent = "12:00"
        await settle()
        expect(search).not.toHaveBeenCalled()
        clock.append(document.createElement("b"))
        await settle()
        expect(search).toHaveBeenCalled()
        search.mockRestore()
    })
    it("asks for the streams of the page again when it comes back from the history", async () => {
        overlay.start()
        await settle()
        const before = getState.mock.calls.length
        const event = new Event("pageshow")
        Object.defineProperty(event, "persisted", {value: true})
        window.dispatchEvent(event)
        await settle()
        expect(getState.mock.calls.length).toBe(before + 1)
        const [startedAt] = getState.mock.calls.at(-1) as unknown as [number]
        expect(startedAt).toBe(performance.timeOrigin)
    })
})
