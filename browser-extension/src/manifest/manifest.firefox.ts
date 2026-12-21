import {
    getBackgroundScript,
    getBaseManifest,
    getBrowserActionInfo,
    getCommonPermissions,
    getHostPermissions
} from "./shared.ts";
import {FIREFOX_EXTENSION_ID} from "./ExtensionIdentity.ts";
import ManifestV2 = chrome.runtime.ManifestV2;
import pkg from "../../package.json" with {type: "json"};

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
                // first version that supports data_collection_permissions on both desktop and Android
                strict_min_version: "142.0",
                // required by Firefox Add-ons, even when the data only goes to an app on the same computer
                data_collection_permissions: {
                    // addresses of the files, and cookies and headers of their website
                    required: ["browsingActivity", "websiteContent"],
                },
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
