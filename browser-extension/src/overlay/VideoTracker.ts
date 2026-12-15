import {getButtonPosition} from "~/overlay/OverlayPosition";
import {OverlayMedia} from "~/overlay/OverlayProtocol";
import {VideoButton} from "~/overlay/VideoButton";
import {getDownloadOptions, VideoSnapshot} from "~/overlay/VideoSource";

const IDLE_DELAY_MS = 3_000

/** Follows one video of the page and keeps its button up to date. */
export class VideoTracker {
    private source = ""
    private isEncrypted = false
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

    update(media: readonly OverlayMedia[], canShow: boolean): void {
        this.button.setOptions(getDownloadOptions(this.takeSnapshot(), media))
        const viewport = {width: document.documentElement.clientWidth || innerWidth, height: innerHeight}
        const isVisible = canShow && this.isOnScreen && isRendered(this.video)
        const position = isVisible ? getButtonPosition(this.video.getBoundingClientRect(), viewport) : null
        this.button.moveTo(position, viewport.height)
        this.button.setIdle(!this.video.paused && Date.now() - this.lastActivityAt > IDLE_DELAY_MS)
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

    private takeSnapshot(): VideoSnapshot {
        const source = this.readSource()
        if (source !== this.source) {
            this.source = source
            this.sourceStartedAt = Date.now()
            this.isEncrypted = false
        }
        return {
            src: source,
            duration: this.video.duration,
            isProtected: this.isEncrypted || Boolean(this.video.mediaKeys),
            sourceStartedAt: this.sourceStartedAt,
        }
    }

    private readSource(): string {
        // with srcObject the video shows a camera or a call, and currentSrc can be outdated
        return this.video.srcObject ? "" : this.video.currentSrc
    }

    private readonly handleEncrypted = (): void => {
        this.takeSnapshot()
        this.isEncrypted = true
    }
}

function isRendered(video: HTMLVideoElement): boolean {
    // not available in older browsers
    return video.checkVisibility?.({checkOpacity: true, checkVisibilityCSS: true}) ?? true
}
