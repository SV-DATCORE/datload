import {HOST_TAG} from "~/overlay/OverlayHost";

export interface FoundVideos {
    videos: HTMLVideoElement[]
    shadowRoots: ShadowRoot[]
}

interface ElementWithClosedShadowRoot extends Element {
    /** Firefox, content scripts only */
    openOrClosedShadowRoot?: ShadowRoot | null
}

/** Finds the videos of a page, including the ones hidden inside web components. */
export function findVideos(root: Document | ShadowRoot): FoundVideos {
    const videos: HTMLVideoElement[] = []
    const shadowRoots: ShadowRoot[] = []
    const pending: (Document | ShadowRoot)[] = [root]
    for (let current = pending.shift(); current !== undefined; current = pending.shift()) {
        for (const element of current.querySelectorAll("*")) {
            if (element.localName === "video") {
                videos.push(element as HTMLVideoElement)
                continue
            }
            const shadowRoot = getShadowRoot(element)
            if (shadowRoot) {
                shadowRoots.push(shadowRoot)
                pending.push(shadowRoot)
            }
        }
    }
    return {videos, shadowRoots}
}

function getShadowRoot(element: Element): ShadowRoot | null {
    if (element.shadowRoot && element.localName !== HOST_TAG) {
        return element.shadowRoot
    }
    if (!element.localName.includes("-") || element.localName === HOST_TAG) {
        return null
    }
    const firefoxShadowRoot = (element as ElementWithClosedShadowRoot).openOrClosedShadowRoot
    if (firefoxShadowRoot !== undefined) {
        return firefoxShadowRoot
    }
    if (
        process.env.EXTENSION_TARGET !== "firefox" &&
        typeof chrome !== "undefined" &&
        chrome.dom?.openOrClosedShadowRoot
    ) {
        return chrome.dom.openOrClosedShadowRoot(element as HTMLElement)
    }
    return null
}
