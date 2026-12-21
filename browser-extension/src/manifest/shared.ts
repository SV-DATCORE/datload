import pkg from "../../package.json" with {type: "json"};
import ManifestPermissions = chrome.runtime.ManifestPermissions;

const ALL_WEB_PAGES = ["*://*/*"]

export function getBaseManifest() {
    const icons = {
        16: "icons/icon-16.png",
        32: "icons/icon-32.png",
        48: "icons/icon-48.png",
        96: "icons/icon-96.png",
        128: "icons/icon-128.png",
    }
    return {
        name: pkg.displayName,
        description: "__MSG_extension_description__",
        version: pkg.version,
        homepage_url: pkg.homepage,
        default_locale: "en",
        icons: icons,
        content_scripts: [
            {
                matches: ALL_WEB_PAGES,
                js: ["src/entrypoint/ContentScript.js"],
            },
            {
                // embedded players live in frames, so this one runs in all of them
                matches: ALL_WEB_PAGES,
                js: ["src/entrypoint/VideoOverlay.js"],
                all_frames: true,
                match_about_blank: true,
            },
        ],
        options_ui: {
            page: "src/entrypoint/OptionUi/index.html",
            open_in_tab: true,
        },
        web_accessible_resources: []
    }
}


export function getBrowserActionInfo() {
    return {
        default_title: pkg.displayName,
        default_popup: "src/entrypoint/BrowserAction/index.html",
    }
}

export function getBackgroundScript() {
    return "src/entrypoint/Background.js"
}

export function getHostPermissions() {
    return ALL_WEB_PAGES
}

export function getCommonPermissions(): ManifestPermissions[] {
    return [
        "contextMenus",
        "webRequest",
        "cookies",
        "storage",
        "tabs",
        "downloads",
        "notifications",
    ]
}
