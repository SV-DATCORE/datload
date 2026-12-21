// Tests that the installed extension puts a new version to work by itself: npm run test:e2e:update [-- chrome edge]
import assert from "node:assert/strict";
import {spawnSync} from "node:child_process";
import {cp, mkdtemp, readdir, readFile, rm, writeFile} from "node:fs/promises";
import {tmpdir} from "node:os";
import {join, resolve} from "node:path";
import puppeteer from "puppeteer-core";
import {findBrowser} from "../scripts/findBrowser.mjs";
import {sleep, waitFor} from "./overlay.mjs";

const EXTENSION_ID = "olldjghhmikjjinkpcfbdhfoneocclhh"
const BUILD_ID_FILE = "build-id.txt"
const NEW_VERSION = "9.9.9"
const NEW_BUILD_ID = "0123456789abcdef"
// the extension looks at its files every 15 seconds, then waits for 2
const RELOAD_TIMEOUT_MS = 40_000
const STABLE_TIME_MS = 20_000
const EXTENSION_PAGE = "src/entrypoint/OptionUi/index.html"

function build(outDir) {
    const result = spawnSync(process.execPath, [resolve("node_modules/vite/bin/vite.js"), "build", "--logLevel", "error"], {
        env: {...process.env, EXTENSION_TARGET: "chrome", EXTENSION_OUT_DIR: outDir},
        stdio: "inherit",
    })
    assert.equal(result.status, 0, "the extension must build")
}

/** Replaces the id in the code too, as a real new build does. */
async function makeNewVersion(source, destination) {
    await cp(source, destination, {recursive: true})
    const oldId = (await readFile(join(source, BUILD_ID_FILE), "utf8")).trim()
    const manifest = JSON.parse(await readFile(join(source, "manifest.json"), "utf8"))
    await writeFile(join(destination, "manifest.json"), JSON.stringify({...manifest, version: NEW_VERSION}))
    let replacements = 0
    for (const entry of await readdir(destination, {recursive: true, withFileTypes: true})) {
        const path = join(entry.parentPath, entry.name)
        if (!entry.isFile() || !/\.(js|txt)$/.test(entry.name)) {
            continue
        }
        const content = await readFile(path, "utf8")
        if (content.includes(oldId)) {
            await writeFile(path, content.replaceAll(oldId, NEW_BUILD_ID))
            replacements++
        }
    }
    assert.ok(replacements >= 2, "the id must be in the code and in its file")
}

/** Opens a page of the extension: the browser closes it when the extension reloads. */
async function openExtensionPage(browser) {
    const page = await browser.newPage()
    await page.goto(`chrome-extension://${EXTENSION_ID}/${EXTENSION_PAGE}`, {timeout: 5_000})
    return page
}

/** Users have to do it as well: without it, the browser turns off the extensions that do not come from a store. */
async function turnOnDeveloperMode(browser) {
    const page = await browser.newPage()
    await page.goto("chrome://extensions")
    await page.evaluate(() => chrome.developerPrivate.updateProfileConfiguration({inDeveloperMode: true}))
    await page.close()
}

async function readVersion(browser) {
    let page
    try {
        page = await openExtensionPage(browser)
        return await page.evaluate(() => chrome.runtime.getManifest().version)
    } catch {
        // the extension is reloading
        return null
    } finally {
        await page?.close().catch(() => undefined)
    }
}

async function testBrowser(name, versions, directory) {
    const installed = join(directory, `installed-${name}`)
    await cp(versions.old, installed, {recursive: true})
    const browser = await puppeteer.launch({
        executablePath: findBrowser(name), headless: !process.env.E2E_HEADFUL, pipe: true, enableExtensions: true,
    })
    try {
        console.info(`\n${name} ${await browser.version()}`)
        await turnOnDeveloperMode(browser)
        assert.equal((await browser.installExtension(installed)).id, EXTENSION_ID)
        assert.notEqual(await waitFor("the first version", () => readVersion(browser)), NEW_VERSION)

        await cp(versions.next, installed, {recursive: true})
        const start = Date.now()
        await waitFor("the new version", async () => await readVersion(browser) === NEW_VERSION, RELOAD_TIMEOUT_MS)
        console.info(`  ok    the new version runs by itself after ${Math.round((Date.now() - start) / 1000)} s`)

        const page = await openExtensionPage(browser)
        await sleep(STABLE_TIME_MS)
        assert.equal(page.isClosed(), false, "it must not reload again when nothing changed")
        console.info("  ok    it does not reload again")
    } finally {
        await browser.close()
    }
}

const directory = await mkdtemp(join(tmpdir(), "datload-update-"))
try {
    const versions = {old: join(directory, "old"), next: join(directory, "next")}
    build(versions.old)
    await makeNewVersion(versions.old, versions.next)
    const names = process.argv.length > 2 ? process.argv.slice(2) : ["chrome", "edge"]
    for (const name of names) {
        await testBrowser(name, versions, directory)
    }
} finally {
    await rm(directory, {recursive: true, force: true, maxRetries: 5, retryDelay: 200})
}
