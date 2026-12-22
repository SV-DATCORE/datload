import {DownloadRequestHeaders, DownloadRequestItem} from "~/interfaces/DownloadRequestItem";
import * as backend from "~/backend/Backend";
import {AppApiError, NetworkError} from "~/backend/BackendError";
import * as DialogUtils from "~/utils/DialogUtil";
import browser, {Tabs} from "webextension-polyfill";
import {defaultDownloadRequestOptions, DownloadRequestOptions} from "~/interfaces/DownloadRequestOptions";
import {getLatestConfig} from "~/configs/Config";
import {run} from "~/utils/ScopeFunctions";
import {DownloadRequestExtraInfo} from "~/interfaces/DownloadRequestExtraInfo";
import {isYouTubeUrl} from "~/media/MediaBlackList";
import {getSeparateCookieStore} from "~/utils/CookieStore";

/** Sends downloads to the app and tells the user about problems with an alert in the page. */
export async function addDownload(
    data: DownloadRequestItem[],
    extraInfo: DownloadRequestExtraInfo,
): Promise<boolean> {
    return !!await usingBackend(() => sendToApp(data, extraInfo), extraInfo.tabId)
}

/** Sends downloads to the app. Rejects when the app cannot be reached or refuses them. */
export async function sendToApp(
    data: DownloadRequestItem[],
    extraInfo: DownloadRequestExtraInfo,
): Promise<boolean> {
    const allowed = data.filter(item => !isYouTubeUrl(item.link) && !isYouTubeUrl(item.downloadPage))
    if (!allowed.length) return false
    const config = getLatestConfig()
    const options: DownloadRequestOptions = {...defaultDownloadRequestOptions}
    if (config.silentAddDownload) {
        options.silentAdd = true
        options.silentStart = config.silentStartDownload
    }
    // every download goes through here: automatic capture copies the headers of the browser's own request
    const items = config.sendHeaders ? allowed : allowed.map(item => ({...item, headers: null}))
    const response = !!await backend.addDownload(items, options, extraInfo)
    if (response && config.silentAddDownload && items.length === 1) {
        run(() => {
            try {
                browser.notifications?.create({
                    type: "basic",
                    iconUrl: browser.runtime.getURL("icons/icon-128.png"),
                    title: browser.i18n.getMessage("datload_notification_title"),
                    message: browser.i18n.getMessage("datload_notification_download_captured_silently")
                })
            } catch (e) {
                console.log("can't send notifications")
            }
        })
    }
    return response
}

export async function getHeadersForUrls(urls: string[], tab?: Tabs.Tab | number) {
    return Promise.all(urls.map(async url => {
        return await getHeadersForUrl(url, tab)
    }));
}

/** @param tab where the user asked for the file: private windows and containers have their own cookies */
export async function getHeadersForUrl(
    url: string,
    tab?: Tabs.Tab | number,
): Promise<DownloadRequestHeaders | null> {
    if (isYouTubeUrl(url)) return null
    try {
        let headers: DownloadRequestHeaders = {}
        const storeId = tab === undefined ? undefined : await getSeparateCookieStore(tab)
        // without the right store, no cookie at all rather than those of the main profile
        const cookie = storeId === null ? "" : (await browser.cookies.getAll({
            url: url,
            storeId: storeId,
        })).map((cookie) => {
            return `${cookie.name}=${cookie.value}`
        }).join("; ")
        if (cookie) {
            headers["Cookie"] = cookie
        }
        headers["Host"] = new URL(url).host
        headers["User-Agent"] = navigator.userAgent
        return headers
    } catch (e) {
        console.log(e)
        return null
    }
}

async function usingBackend<T>(block: () => T, tabId?: number) {
    try {
        return await block()
    } catch (e) {
        if (e instanceof AppApiError) {
            const friendlyNote = browser.i18n.getMessage("connection_error_api_error")
            const loggableReason = e.toLoggableString()
            await DialogUtils.showAlertInCurrentTab(
                `${friendlyNote}\n${loggableReason}`,
                tabId,
            )
        } else if (e instanceof NetworkError) {
            await DialogUtils.showAlertInCurrentTab(
                browser.i18n.getMessage("connection_error_network_error"),
                tabId,
            )
        }
        console.log("Error when using backend api", e)
    }
}

