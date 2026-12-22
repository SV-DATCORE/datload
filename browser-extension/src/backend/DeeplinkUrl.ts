import type {AddDownloadRequest} from "~/interfaces/AddDownloadRequest";
import type {DownloadRequestItem} from "~/interfaces/DownloadRequestItem";
import {isMobile} from "~/utils/platform/Platform";

const SIGN_IN_HEADERS = /^(cookie|authorization)$/i

/**
 * On a computer the app gets the link on its command line, where other programs can read it.
 * Phones have no command line, and the link is their usual way to send a download.
 */
export function isSignInLeftOut(request: AddDownloadRequest): boolean {
    return !isMobile() && request.items.some(({headers}) =>
        Object.keys(headers ?? {}).some(name => SIGN_IN_HEADERS.test(name)))
}

function withoutSignIn(item: DownloadRequestItem): DownloadRequestItem {
    return {
        ...item,
        headers: item.headers && Object.fromEntries(
            Object.entries(item.headers).filter(([name]) => !SIGN_IN_HEADERS.test(name))),
    }
}

export function createAddDownloadDeeplink(request: AddDownloadRequest): string {
    const json = JSON.stringify(isSignInLeftOut(request)
        ? {...request, items: request.items.map(withoutSignIn)}
        : request);
    const encodedData = encodeURIComponent(json)
    return `datload://add?data=${encodedData}`
}
