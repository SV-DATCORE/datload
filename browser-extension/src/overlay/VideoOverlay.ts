import {OverlayClient} from "~/overlay/OverlayClient";
import {OverlayHost} from "~/overlay/OverlayHost";
import {OverlayState} from "~/overlay/OverlayProtocol";
import {VideoButton} from "~/overlay/VideoButton";
import {findVideos} from "~/overlay/VideoFinder";
import {VideoTracker} from "~/overlay/VideoTracker";

const SCAN_DELAY_MS = 400
const REFRESH_INTERVAL_MS = 1_000
const MEDIA_EVENTS = ["loadstart", "loadedmetadata", "durationchange", "emptied", "play", "pause", "encrypted"]

/** Keeps one download button on every video of a frame. */
export class VideoOverlay {
    private readonly trackers = new Map<HTMLVideoElement, VideoTracker>()
    private readonly observedRoots = new WeakSet<Node>()
    private readonly mutations = new MutationObserver(records => {
        // clocks, counters and subtitles only change texts
        if (records.some(hasElementChange)) {
            this.scanSoon()
        }
    })
    private readonly lifetime = new AbortController()
    private state: OverlayState = {enabled: false, media: []}
    private isFirstScan = true
    private scanTimer: ReturnType<typeof setTimeout> | undefined
    private refreshTimer: ReturnType<typeof setInterval> | undefined
    private frameRequest: number | undefined

    constructor(
        private readonly client: OverlayClient,
        private readonly host: OverlayHost,
    ) {
    }

    start(): void {
        const options = {signal: this.lifetime.signal, capture: true, passive: true}
        window.addEventListener("scroll", this.refreshSoon, options)
        window.addEventListener("resize", this.refreshSoon, options)
        window.addEventListener("pointermove", this.handlePointer, options)
        window.addEventListener("pointerdown", this.handlePointerDown, options)
        window.addEventListener("pageshow", this.handlePageShow, options)
        document.addEventListener("fullscreenchange", this.refreshSoon, options)
        this.client.listen(() => void this.loadState())
        this.observeRoot(document)
        this.scan()
        void this.loadState()
    }

    stop(): void {
        this.lifetime.abort()
        this.mutations.disconnect()
        clearTimeout(this.scanTimer)
        clearInterval(this.refreshTimer)
        if (this.frameRequest !== undefined) {
            cancelAnimationFrame(this.frameRequest)
        }
        this.trackers.forEach(tracker => tracker.dispose())
        this.trackers.clear()
        this.host.element.remove()
    }

    private async loadState(): Promise<void> {
        const state = await this.client.getState(performance.timeOrigin)
        if (state) {
            this.state = state
            this.refreshSoon()
            // creating a shadow root announces nothing, but the video inside it makes requests
            this.scanSoon()
        }
    }

    private observeRoot(root: Document | ShadowRoot): void {
        if (this.observedRoots.has(root)) {
            return
        }
        this.observedRoots.add(root)
        this.mutations.observe(root, {childList: true, subtree: true})
        // media events do not leave shadow roots, so each root needs its own listeners
        for (const type of MEDIA_EVENTS) {
            root.addEventListener(type, this.refreshSoon, {signal: this.lifetime.signal, capture: true})
        }
    }

    private scanSoon(): void {
        this.scanTimer ??= setTimeout(() => {
            this.scanTimer = undefined
            this.scan()
        }, SCAN_DELAY_MS)
    }

    private scan(): void {
        if (this.lifetime.signal.aborted || this.stopIfDisconnected()) {
            return
        }
        const {videos, shadowRoots} = findVideos(document)
        shadowRoots.forEach(root => this.observeRoot(root))
        const found = new Set(videos)
        for (const [video, tracker] of this.trackers) {
            if (!found.has(video)) {
                tracker.dispose()
                this.trackers.delete(video)
            }
        }
        videos.filter(video => !this.trackers.has(video)).forEach(video => this.track(video))
        this.isFirstScan = false
        this.updateHost()
        this.refreshSoon()
    }

    /** After an update of the extension, this script stays in the pages that were open but nothing works any more. */
    private stopIfDisconnected(): boolean {
        if (this.client.isConnected()) {
            return false
        }
        this.stop()
        return true
    }

    private track(video: HTMLVideoElement): void {
        const button = new VideoButton(option => this.client.download(option.target))
        // a video that was there before this script may have started at any time since the page opened
        const sourceStartedAt = this.isFirstScan ? performance.timeOrigin : Date.now()
        this.trackers.set(video, new VideoTracker(video, button, sourceStartedAt, this.refreshSoon))
        this.host.root.append(button.element)
    }

    /** Pages without video keep no trace of the extension, and no timer. */
    private updateHost(): void {
        if (this.trackers.size === 0) {
            this.host.element.remove()
            clearInterval(this.refreshTimer)
            this.refreshTimer = undefined
            return
        }
        if (!this.host.element.isConnected) {
            document.documentElement.append(this.host.element)
        }
        // catches what no event announces: layout changes, protections, idle videos
        this.refreshTimer ??= setInterval(() => {
            if (!this.stopIfDisconnected() && !document.hidden) {
                this.updateHost()
                this.refreshSoon()
            }
        }, REFRESH_INTERVAL_MS)
    }

    private readonly refreshSoon = (): void => {
        if (this.trackers.size === 0) {
            return
        }
        this.frameRequest ??= requestAnimationFrame(() => {
            this.frameRequest = undefined
            const canShow = this.state.enabled && !document.fullscreenElement
            const isCall = [...this.trackers.values()].some(tracker => tracker.showsCamera)
            this.trackers.forEach(tracker => tracker.update(this.state.media, canShow, isCall))
        })
    }

    private readonly handlePointer = (event: MouseEvent): void => {
        const isOverVideo = [...this.trackers.values()]
            .filter(tracker => tracker.notePointer(event.clientX, event.clientY))
            .length > 0
        if (isOverVideo) {
            this.refreshSoon()
        }
    }

    private readonly handlePointerDown = (event: MouseEvent): void => {
        this.handlePointer(event)
        if (event.target !== this.host.element) {
            this.trackers.forEach(tracker => tracker.button.closeMenu())
        }
    }

    /** The user came back with the back button: the background still shows the media of the page they left. */
    private readonly handlePageShow = (event: PageTransitionEvent): void => {
        if (event.persisted) {
            void this.loadState()
        }
    }
}

function hasElementChange({addedNodes, removedNodes}: MutationRecord): boolean {
    return [...addedNodes, ...removedNodes].some(node => node.nodeType === Node.ELEMENT_NODE)
}
