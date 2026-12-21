// Tests the built extension in real browsers: npm run test:e2e [-- chrome edge]
import assert from "node:assert/strict";
import {mkdtemp, rm, mkdir} from "node:fs/promises";
import {tmpdir} from "node:os";
import {join, resolve} from "node:path";
import puppeteer from "puppeteer-core";
import {findBrowser} from "../scripts/findBrowser.mjs";
import {createMedia} from "./media.mjs";
import {scenarios} from "./scenarios.mjs";
import {startFakeApp, startMediaServer, startSite} from "./servers.mjs";
import {createPages} from "./pages.mjs";
import {waitFor} from "./overlay.mjs";

// E2E_STORE_DIR points at the extracted Store ZIP, whose ID depends on its path.
const EXTENSION = resolve(process.env.E2E_STORE_DIR || "dist/chrome")
const EXTENSION_ID = "olldjghhmikjjinkpcfbdhfoneocclhh"
const SCREENSHOTS = process.env.E2E_SCREENSHOTS
// part of a scenario title, to run only the matching ones
const ONLY = process.env.E2E_ONLY ?? ""

async function openBrowser(name, appPort) {
    const browser = await puppeteer.launch({
        executablePath: findBrowser(name),
        headless: !process.env.E2E_HEADFUL,
        pipe: true,
        enableExtensions: true,
        defaultViewport: {width: 1000, height: 900},
        args: ["--lang=fr-FR", "--autoplay-policy=no-user-gesture-required", "--mute-audio"],
    })
    const {id} = await browser.installExtension(EXTENSION)
    if (!process.env.E2E_STORE_DIR) assert.equal(id, EXTENSION_ID, "the id must be the one the desktop app accepts")
    const target = await browser.waitForTarget(
        candidate => candidate.type() === "service_worker" && candidate.url().includes(id))
    const worker = await target.worker()
    await waitFor("the extension to start", () => worker.evaluate(() => typeof chrome !== "undefined" && !!chrome.storage))
    // An installed native host could receive the test files when the fake HTTP app refuses them.
    await worker.evaluate(() => {
        chrome.runtime.sendNativeMessage = () => { throw new Error("No native host in this test profile") }
    })
    const setSettings = settings => worker.evaluate(values => chrome.storage.local.set(values), settings)
    await setSettings({port: appPort})
    return {browser, worker, setSettings, extensionId: id}
}

async function testBrowser(name, context) {
    const opened = await openBrowser(name, context.app.port)
    const failures = []
    console.info(`\n${name} ${await opened.browser.version()}`)
    try {
        for (const [title, scenario] of Object.entries(scenarios).filter(([name]) => name.includes(ONLY))) {
            const page = await opened.browser.newPage()
            const session = await page.createCDPSession()
            context.app.received.length = 0
            const screenshot = async label => SCREENSHOTS
                && await page.screenshot({path: join(SCREENSHOTS, `${name}-${label}.png`)})
            const getDownload = () => waitFor("a download sent to the app", () => context.app.received[0])
            try {
                await scenario({...context, ...opened, page, session, screenshot, getDownload})
                console.info(`  ok    ${title}`)
            } catch (error) {
                failures.push(title)
                console.error(`  FAIL  ${title}\n        ${error.message.split("\n").slice(0, 6).join("\n        ")}`)
                await screenshot(`fail-${failures.length}`)
            } finally {
                await page.close()
            }
        }
    } finally {
        await opened.browser.close()
    }
    return failures.length
}

const directory = await mkdtemp(join(tmpdir(), "datload-e2e-"))
const servers = []
try {
    if (SCREENSHOTS) {
        await mkdir(SCREENSHOTS, {recursive: true})
    }
    const media = await createMedia(directory)
    const origins = {}
    const site = await startSite(() => createPages(origins))
    const embed = await startSite(() => createPages(origins))
    const cdn = await startMediaServer(directory, origins)
    const app = await startFakeApp()
    servers.push(site.server, embed.server, cdn.server, app.server)
    Object.assign(origins, {
        site: `http://127.0.0.1:${site.port}`, embed: `http://localhost:${embed.port}`, cdn: `http://127.0.0.1:${cdn.port}`,
    })
    const names = process.argv.length > 2 ? process.argv.slice(2) : ["chrome", "edge"]
    let failures = 0
    for (const name of names) {
        failures += await testBrowser(name, {origins, app, media, downloadDir: join(directory, name)})
    }
    process.exitCode = failures === 0 ? 0 : 1
} finally {
    servers.forEach(server => {
        server.closeAllConnections()
        server.close()
    })
    await rm(directory, {recursive: true, force: true})
}
