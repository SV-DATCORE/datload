import {OVERLAY_STYLES} from "~/overlay/OverlayStyles";

export const HOST_TAG = "datload-video-overlay"
const HIGHEST_Z_INDEX = "2147483647"
const HOST_STYLES: Record<string, string> = {
    all: "initial",
    position: "fixed",
    top: "0",
    left: "0",
    width: "0",
    height: "0",
    "z-index": HIGHEST_Z_INDEX,
    "pointer-events": "none",
    "color-scheme": "dark",
}
// players react to them on the whole page: pause on click, shortcuts on keys
const ISOLATED_EVENTS = [
    "click", "dblclick", "mousedown", "mouseup", "pointerdown", "pointerup", "touchstart", "touchend",
    "keydown", "keyup", "keypress",
]

export interface OverlayHost {
    element: HTMLElement
    root: ShadowRoot
}

/** Holds the buttons out of reach of the styles and scripts of the page. */
export function createOverlayHost(mode: ShadowRootMode = "closed"): OverlayHost {
    const element = document.createElement(HOST_TAG)
    for (const [name, value] of Object.entries(HOST_STYLES)) {
        element.style.setProperty(name, value, "important")
    }
    for (const type of ISOLATED_EVENTS) {
        element.addEventListener(type, event => event.stopPropagation())
    }
    const root = element.attachShadow({mode})
    const styles = document.createElement("style")
    styles.textContent = OVERLAY_STYLES
    root.append(styles)
    return {element, root}
}
