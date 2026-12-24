// Tests that the extension added by hand leaves its place to the one of the store: npm run test:e2e:handover [-- chrome edge]
import assert from "node:assert/strict";
import {spawnSync} from "node:child_process";
import {cp, mkdtemp, readdir, readFile, rm, writeFile} from "node:fs/promises";
import {tmpdir} from "node:os";
import {join, resolve} from "node:path";
import puppeteer from "puppeteer-core";
import {findBrowser} from "../scripts/findBrowser.mjs";
import {sleep, waitFor} from "./overlay.mjs";

const UNPACKED_ID = "olldjghhmikjjinkpcfbdhfoneocclhh"
const STORE_ID = "knaphjlfljpplcijbkbcijehogiflnoe"
const EXTENSION_PAGE = "src/entrypoint/OptionUi/index.html"
// the extension looks for the one of the store every 15 seconds
const HANDOVER_TIMEOUT_MS = 40_000
const ALONE_TIME_MS = 20_000
const SETTINGS = {port: 23456, sendHeaders: false}

function build(outDir, isStoreBuild) {
    const result = spawnSync(process.execPath, [resolve("node_modules/vite/bin/vite.js"), "build", "--logLevel", "error"], {
        env: {
            ...process.env, EXTENSION_TARGET: "chrome", EXTENSION_OUT_DIR: outDir, EXTENSION_STORE_BUILD: String(isStoreBuild),
        },
        stdio: "inherit",
    })
    assert.equal(result.status, 0, "the extension must build")
}

/** Only the store can give its id: here, the browser makes one from the folder of the extension. */
async function lookForStoreId(source, destination, id) {
    await cp(source, destination, {recursive: true})
    let replacements = 0
    for (const entry of await readdir(destination, {recursive: true, withFileTypes: true})) {
        const path = join(entry.parentPath, entry.name)
        if (!entry.isFile() || !entry.name.endsWith(".js")) {
            continue
        }
        const content = await readFile(path, "utf8")
        if (content.includes(STORE_ID)) {
            await writeFile(path, content.replaceAll(STORE_ID, id))
            replacements++
        }
    }
    assert.ok(replacements > 0, "the extension must know the id of the store")
}

async function runInExtension(browser, id, block, argument) {
    const page = await browser.newPage()
    try {
        await page.goto(`chrome-extension://${id}/${EXTENSION_PAGE}`, {timeout: 5_000})
        return await page.evaluate(block, argument)
    } finally {
        await page.close().catch(() => undefined)
    }
}

async function isInstalled(browser, id) {
    return await runInExtension(browser, id, () => chrome.runtime.id).then(found => found === id, () => false)
}

async function testBrowser(name, builds, directory) {
    const browser = await puppeteer.launch({
        executablePath: findBrowser(name), headless: !process.env.E2E_HEADFUL, pipe: true, enableExtensions: true,
    })
    try {
        console.info(`\n${name} ${await browser.version()}`)
        // read the id that the browser gives to this folder, then start without the extension of the store
        const storeId = (await browser.installExtension(builds.store)).id
        await browser.uninstallExtension(storeId)
        const unpacked = join(directory, `unpacked-${name}`)
        await lookForStoreId(builds.unpacked, unpacked, storeId)
        assert.equal((await browser.installExtension(unpacked)).id, UNPACKED_ID)
        await waitFor("the extension added by hand", () => isInstalled(browser, UNPACKED_ID))
        await runInExtension(browser, UNPACKED_ID, settings => chrome.storage.local.set(settings), SETTINGS)
        await sleep(ALONE_TIME_MS)
        assert.ok(await isInstalled(browser, UNPACKED_ID), "it must stay while it is alone")
        console.info("  ok    the extension added by hand stays while it is alone")

        assert.equal((await browser.installExtension(builds.store)).id, storeId)
        const start = Date.now()
        await waitFor("the extension added by hand to leave",
            async () => !await isInstalled(browser, UNPACKED_ID), HANDOVER_TIMEOUT_MS)
        console.info(`  ok    it leaves ${Math.round((Date.now() - start) / 1000)} s after the arrival of the one of the store`)

        const settings = await runInExtension(browser, storeId, keys => chrome.storage.local.get(keys), Object.keys(SETTINGS))
        assert.deepEqual(settings, SETTINGS)
        console.info("  ok    the one of the store has its settings")
    } finally {
        await browser.close()
    }
}

const directory = await mkdtemp(join(tmpdir(), "datload-handover-"))
try {
    const builds = {store: join(directory, "store"), unpacked: join(directory, "unpacked")}
    build(builds.store, true)
    build(builds.unpacked, false)
    const names = process.argv.length > 2 ? process.argv.slice(2) : ["chrome", "edge"]
    await Promise.all(names.map(name => testBrowser(name, builds, directory)))
} finally {
    await rm(directory, {recursive: true, force: true, maxRetries: 5, retryDelay: 200})
}
