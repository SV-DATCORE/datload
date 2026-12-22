import browser from "webextension-polyfill";
import {sendMessage} from "webext-bridge/background"
import {DefinedCommands} from "~/message/Commands";
/** @param tabId where the user asked for the download, when it is known */
export async function showAlertInCurrentTab(message:string, tabId?:number) {
    const targetId=tabId!==undefined && tabId>=0
        ? tabId
        : (await browser.tabs.query({active:true, lastFocusedWindow:true}))[0]?.id
    if (targetId===undefined){
        return
    }

    await sendMessage(
        DefinedCommands.SHOW_ALERT,
        message,
        {
            tabId:targetId,
            context:"content-script"
        }
    )
}
