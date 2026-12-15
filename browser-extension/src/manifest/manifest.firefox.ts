import {
    getBackgroundScript,
    getBaseManifest,
    getBrowserActionInfo,
    getCommonPermissions,
    getHostPermissions
} from "./shared";
import {FIREFOX_EXTENSION_ID} from "./ExtensionIdentity";
import ManifestV2 = chrome.runtime.ManifestV2;
import pkg from "../../package.json";

export function getManifestForFirefox(): ManifestV2 {
    return {
        manifest_version: 2,
        ...getBaseManifest(),
        // Firefox displays this name, but the types describe Chrome, which only accepts an email address
        ...{author: pkg.author} as object,
        background: {
            scripts: [getBackgroundScript()],
        },
        browser_specific_settings: {
            gecko: {
                id: FIREFOX_EXTENSION_ID,
                strict_min_version: "115.0",
            }
        },
        browser_action: getBrowserActionInfo(),
        permissions: [
            ...getHostPermissions(),
            ...getCommonPermissions(),
            // only in firefox as it supports mv2
            "webRequestBlocking",
        ],
        optional_permissions: [
            "nativeMessaging",
        ]
    }
}
