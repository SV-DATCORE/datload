import {createHash} from "crypto";
import {existsSync, readFileSync} from "fs";
import {afterEach, describe, expect, it, vi} from "vitest";
import {
    CHROME_STORE_EXTENSION_ID,
    FIREFOX_EXTENSION_ID,
    UNPACKED_EXTENSION_ID,
    UNPACKED_EXTENSION_PUBLIC_KEY
} from "~/manifest/ExtensionIdentity";
import {getManifest} from "~/manifest/manifest";

const APP_BUILD_FILE = "../shared/app/build.gradle.kts"
const APP_PROPERTIES_FILE = "../gradle.properties"

function computeExtensionId(publicKey: string): string {
    const hash = createHash("sha256").update(Buffer.from(publicKey, "base64")).digest("hex")
    return [...hash.slice(0, 32)].map(c => String.fromCharCode(97 + parseInt(c, 16))).join("")
}

async function loadManifest(target: string, storeBuild = false) {
    vi.resetModules()
    vi.stubEnv("EXTENSION_TARGET", target)
    vi.stubEnv("EXTENSION_STORE_BUILD", String(storeBuild))
    const {getManifest} = await import("~/manifest/manifest")
    return getManifest() as ReturnType<typeof getManifestType> & Record<string, any>
}

declare function getManifestType(): ReturnType<typeof getManifest>

describe("extension identity", () => {
    it("derives the documented id from the public key", () => {
        expect(computeExtensionId(UNPACKED_EXTENSION_PUBLIC_KEY)).toBe(UNPACKED_EXTENSION_ID)
    })
    it("is accepted by the desktop app", () => {
        const appBuild = readFileSync(APP_BUILD_FILE, "utf8")
        expect(appBuild).toContain(`chrome-extension://${UNPACKED_EXTENSION_ID}/`)
        expect(appBuild).toContain(FIREFOX_EXTENSION_ID)
    })
    it("knows the extension of Chrome Web Store that the app installs", () => {
        const properties = readFileSync(APP_PROPERTIES_FILE, "utf8")
        expect(properties).toContain(`BROWSER_EXTENSION.CHROME_STORE_ID=${CHROME_STORE_EXTENSION_ID}`)
    })
})

describe("manifests", () => {
    afterEach(() => vi.unstubAllEnvs())

    it("builds a Manifest V3 package with a fixed id for manual installation", async () => {
        const manifest = await loadManifest("chrome")
        expect(manifest.manifest_version).toBe(3)
        expect(manifest.key).toBe(UNPACKED_EXTENSION_PUBLIC_KEY)
        expect(manifest.permissions).toContain("nativeMessaging")
    })
    it("leaves the key out of store packages", async () => {
        expect(await loadManifest("chrome", true)).not.toHaveProperty("key")
    })
    it("builds the Firefox package with Datload's own id", async () => {
        const manifest = await loadManifest("firefox")
        expect(manifest.manifest_version).toBe(2)
        expect(manifest.browser_specific_settings.gecko.id).toBe(FIREFOX_EXTENSION_ID)
    })
    it("declares to Firefox the data given to the app, with a version that shows it at installation", async () => {
        const {gecko} = (await loadManifest("firefox")).browser_specific_settings
        // links are "browsing activity", cookies and headers are "website content"
        expect(gecko.data_collection_permissions).toEqual({required: ["browsingActivity", "websiteContent"]})
        expect(parseInt(gecko.strict_min_version)).toBeGreaterThanOrEqual(142)
    })
    it("runs the video button in embedded players too", async () => {
        const manifest = await loadManifest("chrome")
        const overlay = manifest.content_scripts!.find((s: any) => s.js[0].includes("VideoOverlay"))
        expect(overlay).toMatchObject({all_frames: true, match_about_blank: true})
    })
    it("only refers to icons that exist", async () => {
        const manifest = await loadManifest("chrome")
        for (const icon of Object.values(manifest.icons!)) {
            expect(existsSync(`public/${icon}`), String(icon)).toBe(true)
        }
    })
})

describe("translations", () => {
    const load = (locale: string) => JSON.parse(readFileSync(`public/_locales/${locale}/messages.json`, "utf8"))

    it("has the same keys in French and English", () => {
        expect(Object.keys(load("fr")).sort()).toEqual(Object.keys(load("en")).sort())
    })
    it("respects the 132 character limit of the stores for the description", () => {
        for (const locale of ["en", "fr"]) {
            expect(load(locale).extension_description.message.length).toBeLessThanOrEqual(132)
        }
    })
})
