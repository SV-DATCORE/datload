export interface Rect {
    left: number
    top: number
    width: number
    height: number
}

export interface Size {
    width: number
    height: number
}

export interface Position {
    x: number
    y: number
}

const MARGIN = 12
const MIN_VIDEO_WIDTH = 160
const MIN_VIDEO_HEIGHT = 90
const MIN_VISIBLE_SIZE = 64

/** Top right corner of the visible part of the video, or null when the button must be hidden. */
export function getButtonPosition(video: Rect, viewport: Size): Position | null {
    if (video.width < MIN_VIDEO_WIDTH || video.height < MIN_VIDEO_HEIGHT) {
        return null
    }
    const left = Math.max(video.left, 0)
    const top = Math.max(video.top, 0)
    const right = Math.min(video.left + video.width, viewport.width)
    const bottom = Math.min(video.top + video.height, viewport.height)
    if (right - left < MIN_VISIBLE_SIZE || bottom - top < MIN_VISIBLE_SIZE) {
        return null
    }
    return {x: right - MARGIN, y: top + MARGIN}
}
