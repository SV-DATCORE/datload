import {DetectedMedia} from "~/media/MediaOnTab";
import {OverlayMedia} from "~/overlay/OverlayProtocol";
import {sanitizeFileName} from "~/utils/FileNameUtils";
import {formatSize} from "~/utils/UnitFormat";

const PAGE_HASH_LENGTH = 6

/** Copies only what the page side may know: headers and cookies stay in the background. */
export function toOverlayMedia(media: DetectedMedia): OverlayMedia {
    return {
        id: media.id,
        type: media.type,
        sourceUrls: media.sourceUrls,
        durationSeconds: media.durationSeconds,
        height: media.height,
        bandwidth: media.bandwidth,
        size: media.sizeBytes === undefined ? undefined : formatSize(media.sizeBytes),
        detectedAt: media.detectedAt,
        isSilent: media.isSilent,
        unavailable: media.unavailable,
    }
}

/** Streams have no name of their own, so they take the title of the page. */
export function createStreamFileName(media: DetectedMedia, page: { title: string, url: string }): string {
    const quality = media.height ? `-${media.height}p` : ""
    return `${sanitizeFileName(page.title)}-${shortHash(page.url)}${quality}.${media.container ?? "ts"}`
}

/** Tells apart the videos of a website that gives the same title to all of its pages. */
function shortHash(text: string): string {
    let hash = 0
    for (let i = 0; i < text.length; i++) {
        hash = (hash * 31 + text.charCodeAt(i)) >>> 0
    }
    return Array.from(
        {length: PAGE_HASH_LENGTH},
        (_, i) => String.fromCharCode(97 + Math.floor(hash / 26 ** i) % 26),
    ).reverse().join("")
}
