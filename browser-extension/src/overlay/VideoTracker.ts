import {getButtonPosition} from "~/overlay/OverlayPosition";
import {OverlayMedia} from "~/overlay/OverlayProtocol";
import {VideoButton} from "~/overlay/VideoButton";
import {
    getDownloadOptions, getUnavailableReason, UnavailableReason, VideoSnapshot, WORKER_SOURCE,
} from "~/overlay/VideoSource";

const IDLE_DELAY_MS = 3_000
// players create their video first, then they fill it, then the playlist is found
const SEARCH_TIME_MS = 5_000

/** Follows one video of the page and keeps its button up to date. */
export class VideoTracker {
    private source = ""
    private isEncrypted = false
    private hasSeenCamera = false
    private lastActivityAt = Date.now()
    private isOnScreen = true
    private readonly intersectionObserver: IntersectionObserver | null

    constructor(
        private readonly video: HTMLVideoElement,
        readonly button: VideoButton,
        private sourceStartedAt: number,
        onVisibilityChanged: () => void,
    ) {
        this.source = this.readSource()
        this.video.addEventListener("encrypted", this.handleEncrypted)
        // unlike the position of the video, it knows about carousels and other scrolling areas
        this.intersectionObserver = typeof IntersectionObserver === "undefined" ? null : new IntersectionObserver(
            entries => {
                this.isOnScreen = entries[entries.length - 1].isIntersecting
                onVisibilityChanged()
            },
            {threshold: [0, 0.25]},
        )
        this.intersectionObserver?.observe(video)
    }

    dispose(): void {
        this.video.removeEventListener("encrypted", this.handleEncrypted)
        this.intersectionObserver?.disconnect()
        this.button.dispose()
    }

    /** True from the first camera image on: the same place stays empty when the camera is off or the call is over. */
    get showsCamera(): boolean {
        this.hasSeenCamera ||= Boolean(this.video.srcObject) && this.readSource() === ""
        return this.hasSeenCamera
    }

    /** @param isCall whether a video of the page shows a camera: the empty ones are waiting for other people */
    update(media: readonly OverlayMedia[], canShow: boolean, isCall: boolean): void {
        const snapshot = this.takeSnapshot(isCall)
        const options = getDownloadOptions(snapshot, media)
        this.button.setOptions(options)
        this.button.setUnavailable(options.length > 0 ? null : this.findReason(snapshot, media))
        const viewport = {width: document.documentElement.clientWidth || innerWidth, height: innerHeight}
        const isVisible = canShow && this.isOnScreen && isRendered(this.video)
        const position = isVisible ? getButtonPosition(this.video.getBoundingClientRect(), viewport) : null
        this.button.moveTo(position, viewport.height)
        this.button.setIdle(!this.video.paused && Date.now() - this.lastActivityAt > IDLE_DELAY_MS)
    }

    private findReason(snapshot: VideoSnapshot, media: readonly OverlayMedia[]): UnavailableReason | null {
        const reason = getUnavailableReason(snapshot, media)
        const isSearching = Date.now() - snapshot.sourceStartedAt < SEARCH_TIME_MS
        return isSearching && (reason === "notFound" || reason === "notStarted") ? null : reason
    }

    /** Returns true when the pointer is over this video. */
    notePointer(x: number, y: number): boolean {
        const {left, top, right, bottom} = this.video.getBoundingClientRect()
        const isInside = x >= left && x <= right && y >= top && y <= bottom
        if (isInside) {
            this.lastActivityAt = Date.now()
        }
        return isInside
    }

    private takeSnapshot(isCall: boolean): VideoSnapshot {
        const source = this.followSource()
        return {
            src: source,
            duration: this.video.duration,
            isProtected: this.isEncrypted || Boolean(this.video.mediaKeys),
            isCamera: source === "" && isCall,
            sourceStartedAt: this.sourceStartedAt,
        }
    }

    private followSource(): string {
        const source = this.readSource()
        if (source !== this.source) {
            this.source = source
            this.sourceStartedAt = Date.now()
            this.isEncrypted = false
        }
        return source
    }

    private readSource(): string {
        const {srcObject, currentSrc} = this.video
        if (!srcObject) {
            return currentSrc
        }
        // currentSrc can be outdated here, and the other objects are cameras and calls
        return isWorkerSource(srcObject) ? WORKER_SOURCE : ""
    }

    private readonly handleEncrypted = (): void => {
        this.followSource()
        this.isEncrypted = true
    }
}

function isWorkerSource(source: object): boolean {
    // not available in older browsers
    return typeof MediaSourceHandle !== "undefined" && source instanceof MediaSourceHandle
}

function isRendered(video: HTMLVideoElement): boolean {
    // not available in older browsers
    return video.checkVisibility?.({checkOpacity: true, checkVisibilityCSS: true}) ?? true
}
