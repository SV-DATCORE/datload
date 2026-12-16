import {MediaPlaylist} from "hls-parser/types";
import * as HLSUtils from "~/media/HLSUtils";
import {StreamProblem} from "~/overlay/OverlayProtocol";
import {getFileExtension, getFileFromUrl} from "~/utils/URLUtils";

/** The file the app makes when it joins the segments of a stream. */
export type StreamContainer = "ts" | "mp4"

export function isComplete(playlist: MediaPlaylist): boolean {
    return playlist.endlist || playlist.playlistType === "VOD"
}

/** Undefined means that the app can download this stream. */
export function findProblem(playlist: MediaPlaylist, url: string): StreamProblem | undefined {
    if (HLSUtils.isMediaPlayListEncrypted(playlist)) {
        return "protected"
    }
    if (!isComplete(playlist)) {
        return "live"
    }
    return findContainer(playlist, url) === undefined ? "format" : undefined
}

/** Undefined when the app cannot join the segments. The app makes the same checks. */
export function findContainer(playlist: MediaPlaylist, url: string): StreamContainer | undefined {
    // a file can only have one initialization segment, and it has to come first
    const initializations = new Set(playlist.segments.map(({map}) => map && JSON.stringify([map.uri, map.byterange])))
    if (initializations.size > 1) {
        return undefined
    }
    const [{uri, map}] = playlist.segments
    if (map) {
        return "mp4"
    }
    const fileName = getFileFromUrl(URL.canParse(uri, url) ? new URL(uri, url).href : "")
    return fileName !== null && getFileExtension(fileName).toLowerCase() === "ts" ? "ts" : undefined
}
