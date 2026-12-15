import {existsSync} from "node:fs";

const CANDIDATES = {
    edge: [
        "C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe",
        "C:/Program Files/Microsoft/Edge/Application/msedge.exe",
        "/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge",
        "/usr/bin/microsoft-edge",
    ],
    chrome: [
        "C:/Program Files/Google/Chrome/Application/chrome.exe",
        "C:/Program Files (x86)/Google/Chrome/Application/chrome.exe",
        "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
        "/usr/bin/google-chrome",
        "/usr/bin/chromium",
    ],
}

/**
 * @param {"edge" | "chrome"} name
 * @returns {string} path of the installed browser
 */
export function findBrowser(name) {
    const path = CANDIDATES[name].find(candidate => existsSync(candidate))
    if (!path) {
        throw new Error(`Cannot find ${name} on this computer.`)
    }
    return path
}
