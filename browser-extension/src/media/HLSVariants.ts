import {MasterPlaylist, Variant} from "hls-parser/types";
import {isLocalAddress} from "~/utils/LocalAddress";

/** What a master playlist says about one of its qualities. */
export interface VariantInfo {
    url: string
    masterUrl: string
    height?: number
    bandwidth?: number
    frameRate?: number
    isSilent: boolean
    isEncrypted: boolean
}

const MAX_VARIANTS = 12

/** Video qualities of a master playlist, without backup servers and audio only streams. */
export function getVideoVariants(playlist: MasterPlaylist, masterUrl: string, isEncrypted: boolean): VariantInfo[] {
    const variants = playlist.variants
        .filter(variant => !variant.isIFrameOnly && URL.canParse(variant.uri, masterUrl))
        // a website must not use the extension to send requests to the devices of the user
        .filter(variant => isLocalAddress(masterUrl) || !isLocalAddress(new URL(variant.uri, masterUrl).href))
    const withPicture = variants.filter(variant => variant.resolution)
    const infos = (withPicture.length > 0 ? withPicture : variants)
        .map(variant => toVariantInfo(variant, masterUrl, isEncrypted))
    const byQuality = new Map<string, VariantInfo>()
    for (const info of infos) {
        const quality = `${info.height}|${info.bandwidth}|${info.frameRate}`
        if (!byQuality.has(quality)) {
            byQuality.set(quality, info)
        }
    }
    return [...byQuality.values()].slice(0, MAX_VARIANTS)
}

/** Playlists that only hold the sound or the subtitles of the videos. */
export function getRenditionUrls(playlist: MasterPlaylist, masterUrl: string): string[] {
    const uris = playlist.variants
        .flatMap(({audio, subtitles}) => [...audio, ...subtitles])
        .flatMap(({uri}) => uri !== undefined && URL.canParse(uri, masterUrl) ? [new URL(uri, masterUrl).href] : [])
    return [...new Set(uris)]
}

function toVariantInfo(variant: Variant, masterUrl: string, isEncrypted: boolean): VariantInfo {
    return {
        url: new URL(variant.uri, masterUrl).href,
        masterUrl,
        height: variant.resolution?.height,
        bandwidth: variant.bandwidth,
        frameRate: variant.frameRate,
        // a rendition without address means that the sound is inside the video stream
        isSilent: variant.audio.length > 0 && variant.audio.every(rendition => rendition.uri),
        isEncrypted,
    }
}
