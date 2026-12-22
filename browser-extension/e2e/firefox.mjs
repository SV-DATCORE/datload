// Tests the built Firefox extension directly in a temporary Firefox profile: node e2e/firefox.mjs
import assert from "node:assert/strict";
import {existsSync, readdirSync} from "node:fs";
import {mkdir, mkdtemp, readFile, rm, stat} from "node:fs/promises";
import {tmpdir} from "node:os";
import {join, resolve} from "node:path";
import puppeteer from "puppeteer-core";
import {createMedia} from "./media.mjs";
import {createPages} from "./pages.mjs";
import {sleep, waitFor} from "./overlay.mjs";
import {findClosedPort, startFakeApp, startMediaServer, startSite} from "./servers.mjs";

const EXTENSION = resolve(process.env.E2E_FIREFOX_DIR || "dist/firefox")
const EXTENSION_ID = "firefox-integration@svdatcore.com"
const EXTENSION_UUID = "11111111-2222-3333-4444-555555555555"
const PLAYER_HEADERS = ["cookie", "referer", "user-agent"]
// what the test website sends as book.zip, slowly and without support for Range
const BOOK = Buffer.concat(Array.from({length: 16}, (_, i) => Buffer.alloc(65536, i)))

function findRecursive(dir, filename) {
    if (!existsSync(dir)) return null
    for (const entry of readdirSync(dir, {withFileTypes: true})) {
        const full = join(dir, entry.name)
        if (entry.isFile() && entry.name.toLowerCase() === filename) return full
        if (entry.isDirectory()) {
            const found = findRecursive(full, filename)
            if (found) return found
        }
    }
    return null
}

function findFirefox() {
    if (process.env.FIREFOX_BIN && existsSync(process.env.FIREFOX_BIN)) {
        return process.env.FIREFOX_BIN
    }
    const direct = [
        "C:/Program Files/Mozilla Firefox/firefox.exe",
        "C:/Program Files (x86)/Mozilla Firefox/firefox.exe",
        join(process.env.LOCALAPPDATA ?? "", "Mozilla Firefox/firefox.exe"),
        "/Applications/Firefox.app/Contents/MacOS/firefox",
        "/usr/bin/firefox",
    ].find(candidate => candidate && existsSync(candidate))
    if (direct) return direct
    const cached = findRecursive(join(tmpdir(), "datload-firefox-bin"), "firefox.exe")
    if (cached) return cached
    throw new Error("Cannot find Firefox on this computer. Set FIREFOX_BIN or install Firefox.")
}

function lowerCaseKeys(headers) {
    return Object.fromEntries(Object.entries(headers).map(([name, value]) => [name.toLowerCase(), value]))
}

async function downloadLikeTheApp({link, headers}) {
    const response = await fetch(link, {headers})
    assert.equal(response.status, 200, `${link} answered ${response.status}`)
    return response
}

/** The driver is not told when a page of an extension is loaded, so the page itself is asked. */
async function openExtensionPage(page, name) {
    const url = `moz-extension://${EXTENSION_UUID}/src/entrypoint/${name}/index.html`
    page.goto(url).catch(() => undefined)
    await waitFor(`${name} page`, () => page.evaluate(
        expected => location.href === expected && document.readyState === "complete", url,
    ).catch(() => false))
}

async function waitForOverlayHost(page) {
    return waitFor("datload-video-overlay host", () => page.evaluate(() => Boolean(document.querySelector("datload-video-overlay"))))
}

async function clickVideoOverlayButton(page, selector = "video") {
    const box = await waitFor("video bounding box", async () => {
        const rect = await page.evaluate(sel => {
            const el = document.querySelector(sel)
            if (!el) return null
            const r = el.getBoundingClientRect()
            return r.width >= 160 && r.height >= 90 ? {left: r.left, top: r.top, right: r.right, bottom: r.bottom} : null
        }, selector)
        return rect
    })
    // OverlayPosition places the trigger button anchored at (right - 12, top + 12) going left/down.
    await page.mouse.click(box.right - 28, box.top + 24)
    return box
}

/** Windows can keep a file that has just been written busy for a moment, and only a recursive removal tries again. */
function removeDownload(path) {
    return rm(path, {recursive: true, force: true, maxRetries: 10, retryDelay: 100})
}

async function waitForFileComplete(filePath, expectedSize, timeout = 15_000) {
    return waitFor(`downloaded file ${filePath}`, async () => {
        const info = await stat(filePath).catch(() => null)
        const partExists = existsSync(`${filePath}.part`)
        return info && info.size === expectedSize && !partExists
    }, timeout)
}

const directory = await mkdtemp(join(tmpdir(), "datload-firefox-e2e-"))
const downloadDir = join(directory, "downloads")
await mkdir(downloadDir, {recursive: true})
const servers = []
let browser

try {
    const firefoxPath = findFirefox()
    const media = await createMedia(directory)
    const origins = {}
    const site = await startSite(() => createPages(origins))
    const embed = await startSite(() => createPages(origins))
    const cdn = await startMediaServer(directory, origins)
    const app = await startFakeApp()
    servers.push(site.server, embed.server, cdn.server, app.server)
    Object.assign(origins, {
        site: `http://127.0.0.1:${site.port}`,
        embed: `http://localhost:${embed.port}`,
        cdn: `http://127.0.0.1:${cdn.port}`,
    })

    browser = await puppeteer.launch({
        browser: "firefox",
        executablePath: firefoxPath,
        headless: !process.env.E2E_HEADFUL,
        // recent versions refuse to open the pages of an extension without it
        env: {...process.env, MOZ_REMOTE_ALLOW_SYSTEM_ACCESS: "1"},
        defaultViewport: {width: 1000, height: 900},
        extraPrefsFirefox: {
            "extensions.webextensions.uuids": JSON.stringify({[EXTENSION_ID]: EXTENSION_UUID}),
            "browser.download.folderList": 2,
            "browser.download.dir": downloadDir,
            "browser.download.useDownloadDir": true,
            "browser.helperApps.neverAsk.saveToDisk": "application/zip,application/octet-stream",
            "media.autoplay.default": 0,
            "media.volume_scale": "0.0",
            "intl.accept_languages": "fr-FR, fr, en-US, en",
        },
    })

    console.info(`\nfirefox ${await browser.version()}`)
    const installed = await browser.installExtension(EXTENSION)
    assert.equal(installed.id, EXTENSION_ID, "Firefox extension id must match Datload's manifest id")

    // Configure the extension to talk to our fake local app via its own extension page.
    const setAppPort = async appPort => {
        const configPage = await browser.newPage()
        await openExtensionPage(configPage, "OptionUi")
        await waitFor("extension storage ready", () => configPage.evaluate(() => typeof browser !== "undefined" && Boolean(browser.storage?.local)))
        await configPage.evaluate(port => browser.storage.local.set({port}), appPort)
        await sleep(400)
        await configPage.close()
    }
    await setAppPort(app.port)

    const getDownload = () => waitFor("a download sent to the app", () => app.received[0])
    // a second request would lose the files whose link only works once
    const assertAskedOnce = () => assert.equal(site.requests.filter(path => path === "/book.zip").length, 1)
    const failures = []

    const firefoxScenarios = {
        "shows OptionUi, BrowserAction, and DeeplinkPage with SV DATCORE signature and no errors": async (page) => {
            const pageErrors = []
            page.on("pageerror", error => pageErrors.push(String(error)))
            for (const name of ["OptionUi", "BrowserAction", "DeeplinkPage"]) {
                await openExtensionPage(page, name)
                const signature = await waitFor(`${name} signature`, () => page.evaluate(() => {
                    // the link to get the app goes to the same address
                    const link = [...document.querySelectorAll('a[href="https://svdatcore.com"][rel="noopener"]')]
                        .find(({textContent}) => textContent.includes("DATCORE"))
                    if (!link) return null
                    return {
                        text: link.parentElement?.textContent?.trim(),
                        line: getComputedStyle(link).textDecorationLine,
                    }
                }))
                assert.deepEqual(signature, {text: "Powered by SV\u00a0DATCORE", line: "none"})
            }
            assert.deepEqual(pageErrors, [])
        },
        "selection popup skips YouTube and sends the ordinary link": async (page) => {
            await page.goto(`${origins.site}/links`)
            await sleep(800)
            await page.mouse.move(1, 25)
            await page.mouse.down()
            await page.mouse.move(380, 25, {steps: 8})
            await page.mouse.up()
            await waitFor("selection popup", () => page.evaluate(() => Boolean(document.querySelector(".datload-selection-popup"))))
            await page.evaluate(() => {
                const btn = document.querySelector(".datload-selection-popup")?.shadowRoot?.querySelector(".download-btn")
                if (!btn) throw new Error("download-btn missing")
                const rect = btn.getBoundingClientRect()
                window.__popupBtn = {x: rect.left + rect.width / 2, y: rect.top + rect.height / 2}
            })
            const pos = await page.evaluate(() => window.__popupBtn)
            await page.mouse.click(pos.x, pos.y)
            assert.deepEqual((await getDownload()).items.map(item => item.link), [`${origins.site}/book.zip`])
        },
        "sends a direct MP4 video with player headers": async (page) => {
            await page.goto(`${origins.site}/file`)
            await waitForOverlayHost(page)
            await sleep(700)
            await clickVideoOverlayButton(page)
            const {items: [item]} = await getDownload()
            assert.equal(item.link, `${origins.cdn}/film.mp4`)
            assert.equal(item.type, "http")
            assert.equal(item.downloadPage, `${origins.site}/file`)
            const headers = lowerCaseKeys(item.headers)
            PLAYER_HEADERS.forEach(name => assert.ok(headers[name], `${name} is missing`))
            await downloadLikeTheApp(item)
        },
        "offers HLS qualities and downloads selected quality": async (page) => {
            await page.goto(`${origins.site}/stream`)
            await waitForOverlayHost(page)
            await waitFor("video ready", () => page.evaluate(() => document.querySelector("video")?.readyState > 0))
            await sleep(1_200)
            const box = await clickVideoOverlayButton(page)
            await sleep(300)
            // the best quality (720p) is under the button and the title of the menu
            await page.mouse.click(box.right - 40, box.top + 125)
            const {items: [item]} = await getDownload()
            assert.equal(item.link, `${origins.cdn}/720/index.m3u8`)
            assert.equal(item.type, "hls")
            const playlist = await (await downloadLikeTheApp(item)).text()
            assert.match(playlist, /part0\.ts/)
        },
        "offers fMP4 HLS stream as MP4": async (page) => {
            await page.goto(`${origins.site}/fmp4-stream`)
            await waitForOverlayHost(page)
            await waitFor("fMP4 video ready", () => page.evaluate(() => document.querySelector("video")?.readyState > 0))
            await sleep(1_200)
            await clickVideoOverlayButton(page)
            const {items: [item]} = await getDownload()
            assert.equal(item.link, `${origins.cdn}/fmp4/index.m3u8`)
            assert.equal(item.type, "hls")
            assert.match(item.suggestedName, /\.mp4$/)
        },
        "finds videos inside a closed web component via Firefox openOrClosedShadowRoot": async (page) => {
            await page.goto(`${origins.site}/component`)
            await waitForOverlayHost(page)
            await sleep(700)
            const box = await page.evaluate(() => {
                const r = document.querySelector("my-player").getBoundingClientRect()
                return {right: r.right, top: r.top}
            })
            await page.mouse.click(box.right - 28, box.top + 24)
            const {items: [item]} = await getDownload()
            assert.equal(item.link, `${origins.cdn}/film.mp4`)
        },
        "capture waits for acceptance and keeps file intact on refusal or disconnection": async (page) => {
            await page.goto(`${origins.site}/capture`)
            try {
                for (const status of [200, 503, 0]) {
                    const targetFile = join(downloadDir, "book.zip")
                    await removeDownload(targetFile)
                    await removeDownload(`${targetFile}.part`)
                    Object.assign(app.reply, {status, delay: 450})
                    app.received.length = 0
                    site.requests.length = 0
                    await page.click("a")
                    if (status === 200) {
                        await getDownload()
                        await sleep(1_200)
                        assert.equal(app.received.length, 1)
                        assert.equal(existsSync(targetFile), false, "accepted download should not be saved by Firefox")
                    } else {
                        await waitForFileComplete(targetFile, BOOK.length)
                        assert.equal(app.received.length, status ? 1 : 0)
                        assert.ok(BOOK.equals(await readFile(targetFile)), `book.zip mismatch for status ${status}`)
                        assertAskedOnce()
                    }
                }
            } finally {
                Object.assign(app.reply, {status: 200, delay: 0})
            }
        },
        "a closed app leaves the browser's own download running": async (page) => {
            const targetFile = join(downloadDir, "book.zip")
            await removeDownload(targetFile)
            await setAppPort(await findClosedPort())
            try {
                await page.goto(`${origins.site}/capture`)
                site.requests.length = 0
                await page.click("a")
                await waitForFileComplete(targetFile, BOOK.length, 30_000)
                assert.ok(BOOK.equals(await readFile(targetFile)))
                assertAskedOnce()
            } finally {
                await setAppPort(app.port)
            }
        },
        "leaves pages without video untouched": async (page) => {
            await page.goto(`${origins.site}/empty`)
            await sleep(1_500)
            assert.equal(await page.evaluate(() => document.querySelector("datload-video-overlay")), null)
        },
    }

    for (const [title, run] of Object.entries(firefoxScenarios)) {
        const page = await browser.newPage()
        app.received.length = 0
        try {
            await run(page)
            console.info(`  ok    ${title}`)
        } catch (error) {
            failures.push(title)
            console.error(`  FAIL  ${title}\n        ${error.message.split("\n").slice(0, 6).join("\n        ")}`)
        } finally {
            await page.close()
        }
    }
    process.exitCode = failures.length === 0 ? 0 : 1
} finally {
    await browser?.close().catch(() => undefined)
    servers.forEach(server => {
        server.closeAllConnections()
        server.close()
    })
    await rm(directory, {recursive: true, force: true, maxRetries: 5, retryDelay: 200})
}
