import {
    getBackgroundScript,
    getBaseManifest,
    getBrowserActionInfo,
    getCommonPermissions,
    getHostPermissions
} from "./shared.ts";
import {UNPACKED_EXTENSION_PUBLIC_KEY} from "./ExtensionIdentity.ts";
import ManifestV3 = chrome.runtime.ManifestV3;

/**
 * Used by Chrome, Edge, Opera, Brave and Vivaldi.
 * @param isStoreBuild stores refuse packages that contain a "key"
 */
export function getManifestForChrome(isStoreBuild: boolean): ManifestV3 {
    return {
        // as far as I know manifest version 3 does not allow request blocking
        manifest_version: 3,
        ...getBaseManifest(),
        ...(isStoreBuild ? {} : {key: UNPACKED_EXTENSION_PUBLIC_KEY}),
        // first version with everything the video button uses (URL.canParse)
        minimum_chrome_version: "120",
        background: {
            service_worker: getBackgroundScript(),
        },
        action: getBrowserActionInfo(),
        host_permissions: getHostPermissions(),
        permissions: [
            ...getCommonPermissions(),
            "nativeMessaging",
        ],
    }
}
