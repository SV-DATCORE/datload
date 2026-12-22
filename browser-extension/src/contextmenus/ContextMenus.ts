import browser from "webextension-polyfill";
import * as Configs from "~/configs/Config"
import {DownloadRequestItem, DownloadRequestHeaders} from "~/interfaces/DownloadRequestItem";
import {sendMessage} from "webext-bridge/background"
import {addDownload, getHeadersForUrl} from "~/background/actions";
import {DefinedCommands} from "~/message/Commands";
import {distinctUntilChanged, map} from "rxjs";
import {DisposablePossibleType} from "~/utils/disposable";
import {isContextMenuAvailable} from "~/contextmenus/ContextMenuAvailabilityCheck";
import {isYouTubeUrl} from "~/media/MediaBlackList";

const optionIds = Object.freeze({
    downloadWithDatload: "download-with-datload",
    downloadSelectedWithDatload: "download-selected-with-datload",
})

async function recreateOptions(
    contextMenuEnabled: boolean
) {
    await browser.contextMenus.removeAll()
    if (contextMenuEnabled) {
        browser.contextMenus.create({
            id: optionIds.downloadSelectedWithDatload,
            title: browser.i18n.getMessage("context_menu_download_selected_links_with_datload"),
            contexts: [
                "selection"
            ]
        })
        browser.contextMenus.create({
            id: optionIds.downloadWithDatload,
            title: browser.i18n.getMessage("context_menu_download_with_datload"),
            contexts: [
                "link", "audio", "video", "image"
            ]
        })
    }
}

function createOnCLickHandlers() {
    browser.contextMenus.onClicked.addListener(async (args, clickedTab) => {
        if (isYouTubeUrl(args.pageUrl) || isYouTubeUrl(args.frameUrl) || isYouTubeUrl(clickedTab?.url)) return
        switch (args.menuItemId) {
            case optionIds.downloadWithDatload:
                const link = args.linkUrl || args.srcUrl
                if (!link || isYouTubeUrl(link)) return
                const downloadPage = args.pageUrl ?? null
                const description = args.linkText ?? null
                let headers: DownloadRequestHeaders | null = null
                if (Configs.getLatestConfig().sendHeaders) {
                    headers = await getHeadersForUrl(link, clickedTab)
                }
                const downloadRequest: DownloadRequestItem = {
                    link: link,
                    description: description,
                    downloadPage: downloadPage,
                    headers: headers,
                    suggestedName: null,
                    type: "http",
                }
                await addDownload(
                    [downloadRequest],
                    {
                        tabId: clickedTab?.id
                    }
                )
                // backgroundReceiveMessage(addDownloadCommand([downloadRequest]))
                break
            case optionIds.downloadSelectedWithDatload:
                // the tab has to come from the click itself, tabs.query({active:true})
                // returns the active tab of every window and the first one is rarely ours
                const tabId = clickedTab?.id
                    ?? (await browser.tabs.query({active: true, currentWindow: true}))[0]?.id
                if (tabId === undefined) {
                    break
                }
                await sendMessage(
                    DefinedCommands.CHECK_SELECTED_TEXT_FOR_LINKS,
                    null,
                    {
                        tabId: tabId,
                        context: "content-script",
                    }
                )
                break
        }

    })
}

function updateOptionsOnConfigChanges() {
    return Configs.getOnChanged()
        .pipe(map(value => value.contextMenuEnabled))
        .pipe(distinctUntilChanged())
        .subscribe(async (enabled) => {
            await recreateOptions(enabled)
        })
}

export function initializeOptions(): DisposablePossibleType {
    if (!isContextMenuAvailable()) {
        // there is no context menus
        return () => {
        }
    }
    const subscription = updateOptionsOnConfigChanges()
    createOnCLickHandlers()
    return () => {
        subscription.unsubscribe()
    }
}
