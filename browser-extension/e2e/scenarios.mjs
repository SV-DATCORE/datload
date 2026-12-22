import assert from "node:assert/strict";
import {readFile} from "node:fs/promises";
import {join} from "node:path";
import {findInOverlay, sleep, waitFor, waitForButtons, waitForMessage} from "./overlay.mjs";

const PLAYER_HEADERS = ["cookie", "referer", "user-agent"]

/** Downloads like the app does, to prove that the headers are enough for the video server. */
async function downloadLikeTheApp({link, headers}) {
    const response = await fetch(link, {headers})
    assert.equal(response.status, 200, `${link} answered ${response.status}`)
    return response
}

function lowerCaseKeys(headers) {
    return Object.fromEntries(Object.entries(headers).map(([name, value]) => [name.toLowerCase(), value]))
}

async function getFrameSession(browser, urlPart) {
    const target = await browser.waitForTarget(candidate => candidate.url().includes(urlPart) && candidate.type() !== "page")
    return target.createCDPSession()
}

/** Waits for the frame to get the mouse: when it has just appeared, the browser still sends it to the page around. */
async function clickInFrame(page, session, position) {
    const frame = await (await page.$("iframe")).boundingBox()
    const x = frame.x + position.x
    const y = frame.y + position.y
    await waitFor("the frame to get the mouse", async () => {
        await page.mouse.move(x, y)
        const {result} = await session.send("Runtime.evaluate", {
            expression: "performance.eventCounts.get('pointerover') > 0", returnByValue: true,
        })
        return result.value
    })
    await page.mouse.click(x, y)
}

async function waitForChoice(session) {
    return waitFor("a button that offers a choice", async () => {
        const [button] = await findInOverlay(session, ".trigger")
        return button && /(choisir|choose)/.test(button.label) && button
    })
}

async function waitForQualities(session) {
    return waitFor("the named qualities", async () => {
        const items = await findInOverlay(session, "[role=menuitem]")
        return items.length === 2 && items.every(({text}) => /^\d+p/.test(text)) && items
    })
}

export const scenarios = {
    "selection skips YouTube and sends the ordinary link": async ({page, session, origins, getDownload}) => {
        await page.goto(`${origins.site}/links`)
        // The script loads asynchronously at document_idle, after the page's load event.
        const {result: {objectId}} = await session.send("Runtime.evaluate", {expression: "document"})
        await waitFor("selection listener", async () => {
            const {listeners} = await session.send("DOMDebugger.getEventListeners", {objectId, pierce: true})
            return listeners.some(listener => listener.type === "selectionchange")
        })
        await page.mouse.move(1, 25)
        await page.mouse.down()
        await page.mouse.move(380, 25, {steps: 8})
        await page.mouse.up()
        await page.waitForSelector(".datload-selection-popup")
        const button = await page.evaluateHandle(() =>
            document.querySelector(".datload-selection-popup").shadowRoot.querySelector(".download-btn"))
        await button.click()
        assert.deepEqual((await getDownload()).items.map(item => item.link), [`${origins.site}/book.zip`])
    },
    "capture waits for acceptance and keeps the file on refusal or disconnection": async ({
        page, session, origins, app, downloadDir,
    }) => {
        await page.goto(`${origins.site}/capture`)
        const states = []
        session.on("Browser.downloadProgress", event => states.push(event.state))
        try {
            for (const status of [200, 503, 0]) {
                const downloadPath = join(downloadDir, String(status))
                await session.send("Browser.setDownloadBehavior", {behavior: "allow", downloadPath, eventsEnabled: true})
                Object.assign(app.reply, {status, delay: 450})
                app.received.length = 0
                states.length = 0
                await page.click("a")
                const result = await waitFor("download completion", () =>
                    states.find(state => state === "completed" || state === "canceled"))
                assert.equal(result, status === 200 ? "canceled" : "completed", `app status ${status}`)
                assert.equal(app.received.length, status ? 1 : 0)
                if (status !== 200) {
                    const expected = Buffer.concat(Array.from({length: 16}, (_, i) => Buffer.alloc(65536, i)))
                    assert.ok(expected.equals(await readFile(join(downloadPath, "book.zip"))))
                }
            }
        } finally {
            Object.assign(app.reply, {status: 200, delay: 0})
            await session.send("Browser.setDownloadBehavior", {behavior: "default"})
        }
    },
    "sends a video file with the headers of the player": async ({page, session, origins, getDownload, screenshot}) => {
        await page.goto(`${origins.site}/file`)
        const [button] = await waitForButtons(session, 1)
        assert.match(button.label, /^(Télécharger|Download)/)
        await screenshot("file")
        await page.mouse.click(button.x, button.y)
        await waitForMessage(session, "Datload")
        const {items: [item]} = await getDownload()
        await screenshot("file-sent")
        assert.equal(item.link, `${origins.cdn}/film.mp4`)
        assert.equal(item.type, "http")
        assert.equal(item.downloadPage, `${origins.site}/file`)
        const headers = lowerCaseKeys(item.headers)
        PLAYER_HEADERS.forEach(name => assert.ok(headers[name], `${name} is missing`))
        assert.equal(headers.range, undefined)
        await downloadLikeTheApp(item)
    },
    "offers every quality of a stream played with hls.js": async ({page, session, origins, getDownload, screenshot}) => {
        await page.goto(`${origins.site}/stream`)
        const button = await waitForChoice(session)
        await page.mouse.click(button.x, button.y)
        const items = await waitForQualities(session)
        await screenshot("stream-menu")
        assert.deepEqual(items.map(({text}) => text.slice(0, 4)), ["720p", "360p"])
        await page.mouse.click(items[0].x, items[0].y)
        const {items: [item]} = await getDownload()
        assert.equal(item.link, `${origins.cdn}/720/index.m3u8`)
        assert.equal(item.type, "hls")
        assert.match(item.suggestedName, /^Film d’été _ essai-[a-z]{6}-720p\.ts$/)
        const playlist = await (await downloadLikeTheApp(item)).text()
        assert.match(playlist, /part0\.ts/)
    },
    "finds streams whose address does not say what they are": async ({page, session, origins, getDownload}) => {
        await page.goto(`${origins.site}/unnamed-stream`)
        const button = await waitForChoice(session)
        await page.mouse.click(button.x, button.y)
        const items = await waitForQualities(session)
        await page.mouse.click(items[0].x, items[0].y)
        const {items: [item]} = await getDownload()
        assert.equal(item.link, `${origins.cdn}/720/index.m3u8`)
    },
    "offers the streams made of pieces of MP4 as an MP4 file": async ({page, session, origins, getDownload, screenshot}) => {
        await page.goto(`${origins.site}/fmp4-stream`)
        const [button] = await waitForButtons(session, 1)
        assert.match(button.label, /^(Télécharger|Download)/)
        await page.mouse.click(button.x, button.y)
        await waitForMessage(session, "Datload")
        await screenshot("fmp4-stream")
        const {items: [item]} = await getDownload()
        assert.equal(item.link, `${origins.cdn}/fmp4/index.m3u8`)
        assert.equal(item.type, "hls")
        assert.match(item.suggestedName, /\.mp4$/)
    },
    "does not take the sound of a stream for another video": async ({page, session, origins, getDownload, screenshot}) => {
        await page.goto(`${origins.site}/split-stream`)
        const button = await waitForChoice(session)
        await page.waitForFunction(() => document.querySelector("video").readyState > 0)
        await page.mouse.click(button.x, button.y)
        const items = await waitFor("the menu", async () => {
            const items = await findInOverlay(session, "[role=menuitem]")
            return items.length > 0 && items
        })
        await screenshot("split-stream")
        assert.equal(items.length, 1)
        assert.match(items[0].text, /^360p(Sans le son|No sound)/i)
        await page.mouse.click(items[0].x, items[0].y)
        const {items: [item]} = await getDownload()
        assert.equal(item.link, `${origins.cdn}/split/index0.m3u8`)
    },
    "explains why a video cannot be downloaded": async ({page, session, origins, app, screenshot}) => {
        for (const [path, explanation] of [["changing-stream", /format/], ["empty-player", /(Lancez|Start)/]]) {
            await page.goto(`${origins.site}/${path}`)
            const [button] = await waitForButtons(session, 1)
            assert.match(button.label, /(ne peut pas|cannot)/)
            await screenshot(`${path}-closed`)
            await page.mouse.click(button.x, button.y)
            await waitFor("the reason", async () => {
                const [message] = await findInOverlay(session, "[role=status]")
                return explanation.test(message?.text ?? "")
            })
            await screenshot(path)
        }
        assert.equal(app.received.length, 0)
    },
    "leaves cameras and video calls alone": async ({page, session, origins}) => {
        await page.goto(`${origins.site}/camera`)
        await page.waitForFunction(() => document.getElementById("player").readyState > 0)
        await sleep(2_000)
        await waitForButtons(session, 0)
    },
    "finds streams played by the browser itself": async ({page, session, origins, screenshot}) => {
        await page.goto(`${origins.site}/native-stream`)
        const canPlay = await page.evaluate(() =>
            document.createElement("video").canPlayType("application/vnd.apple.mpegurl") !== "")
        if (!canPlay) {
            return
        }
        await waitForButtons(session, 1)
        await screenshot("native-stream")
    },
    "works in a player embedded from another website": async ({browser, page, origins, getDownload}) => {
        await page.goto(`${origins.site}/embedded`)
        const session = await getFrameSession(browser, `${origins.embed}/file`)
        const [button] = await waitForButtons(session, 1)
        await clickInFrame(page, session, button)
        const {items: [item]} = await getDownload()
        assert.equal(item.link, `${origins.cdn}/film.mp4`)
        assert.equal(item.downloadPage, `${origins.site}/embedded`)
        assert.ok(lowerCaseKeys(item.headers).referer.startsWith(origins.embed))
    },
    "works in a sandboxed player": async ({browser, page, origins}) => {
        await page.goto(`${origins.site}/sandboxed`)
        const session = await getFrameSession(browser, `${origins.embed}/stream`)
        await waitForButtons(session, 1)
    },
    "works in a frame without address": async ({page, session, origins}) => {
        await page.goto(`${origins.site}/blank-frame`)
        await waitForButtons(session, 1)
    },
    "finds videos added later inside a closed web component": async ({page, session, origins}) => {
        await page.goto(`${origins.site}/component`)
        await waitForButtons(session, 1)
    },
    "follows the videos when the page scrolls": async ({page, session, origins}) => {
        await page.goto(`${origins.site}/two`)
        const [first] = await waitForButtons(session, 2)
        await page.evaluate(() => {
            document.body.style.height = "3000px"
            scrollTo(0, 100)
        })
        await waitFor("the button to follow", async () => {
            const [moved] = await findInOverlay(session, ".trigger")
            return moved && Math.abs(first.y - 100 - moved.y) <= 60 && moved.y !== first.y
        })
        await page.evaluate(() => scrollTo(0, 2000))
        await waitForButtons(session, 0)
    },
    "cannot be hidden, clicked or watched by the page": async ({page, session, origins, app, getDownload}) => {
        await page.goto(`${origins.site}/hostile`)
        const [button] = await waitForButtons(session, 1)
        await sleep(500)
        assert.equal(app.received.length, 0)
        await page.mouse.click(button.x, button.y)
        await getDownload()
    },
    "can be used with the keyboard": async ({page, session, origins, app, getDownload}) => {
        await page.goto(`${origins.site}/stream`)
        await waitForChoice(session)
        await page.keyboard.press("Tab")
        await page.keyboard.press("Enter")
        await waitForQualities(session)
        await page.keyboard.press("Escape")
        await waitFor("the menu to close", async () => (await findInOverlay(session, "[role=menuitem]")).length === 0)
        assert.equal(app.received.length, 0)
        await page.keyboard.press("Enter")
        await waitForQualities(session)
        await page.keyboard.press("Home")
        await page.keyboard.press("ArrowDown")
        await page.keyboard.press("Enter")
        const {items: [item]} = await getDownload()
        assert.equal(item.link, `${origins.cdn}/360/index.m3u8`)
    },
    "explains what to do when the app is closed": async ({page, session, origins, app, screenshot}) => {
        app.reply.status = 0
        try {
            await page.goto(`${origins.site}/file`)
            const [button] = await waitForButtons(session, 1)
            await page.mouse.click(button.x, button.y)
            await waitFor("an explanation", async () => {
                const [message] = await findInOverlay(session, "[role=status]")
                return /(Ouvrez|Open)/.test(message?.text ?? "")
            }, 20_000)
            await screenshot("app-closed")
        } finally {
            app.reply.status = 200
        }
    },
    "disappears when it is turned off, without reloading": async ({page, session, origins, setSettings}) => {
        await page.goto(`${origins.site}/file`)
        await waitForButtons(session, 1)
        await setSettings({videoButtonEnabled: false})
        await waitForButtons(session, 0)
        await setSettings({videoButtonEnabled: true, blacklistedUrls: ["127.0.0.1"]})
        await sleep(1_500)
        await waitForButtons(session, 0)
        await setSettings({blacklistedUrls: []})
        await waitForButtons(session, 1)
    },
    "still sends the headers after the page was reloaded": async ({page, session, origins, getDownload}) => {
        await page.goto(`${origins.site}/file`)
        await waitForButtons(session, 1)
        await page.reload()
        const [button] = await waitForButtons(session, 1)
        await page.mouse.click(button.x, button.y)
        const {items: [item]} = await getDownload()
        const headers = lowerCaseKeys(item.headers)
        PLAYER_HEADERS.forEach(name => assert.ok(headers[name], `${name} is missing`))
        await downloadLikeTheApp(item)
    },
    "finds the streams again when the user goes back to the page": async ({page, session, origins, getDownload}) => {
        await page.goto(`${origins.site}/stream`)
        await waitForChoice(session)
        await page.evaluate(() => addEventListener("pageshow", event => { window.wasKept = event.persisted }))
        await page.goto(`${origins.site}/two`)
        await waitForButtons(session, 2)
        await page.goBack()
        assert.equal(await page.evaluate(() => window.wasKept), true, "the browser did not keep the page, nothing is proved")
        await waitForButtons(session, 1)
        const button = await waitForChoice(session)
        await page.mouse.click(button.x, button.y)
        const items = await waitForQualities(session)
        await page.mouse.click(items[0].x, items[0].y)
        const {items: [item]} = await getDownload()
        assert.equal(item.link, `${origins.cdn}/720/index.m3u8`)
    },
    "opens the menu above the button at the bottom of the window": async ({page, session, origins, getDownload, screenshot}) => {
        await page.goto(`${origins.site}/stream`)
        await waitForChoice(session)
        await page.evaluate(() => {
            document.body.style.paddingTop = `${innerHeight - 120}px`
        })
        const button = await waitFor("the button at the bottom", async () => {
            const [found] = await findInOverlay(session, ".trigger")
            return found?.y > 700 && found
        })
        await page.mouse.click(button.x, button.y)
        const items = await waitForQualities(session)
        await screenshot("menu-above")
        assert.ok(items.every(({y}) => y > 0 && y < button.y), "the qualities must be above the button")
        await page.mouse.click(items[1].x, items[1].y)
        const {items: [item]} = await getDownload()
        assert.equal(item.link, `${origins.cdn}/360/index.m3u8`)
    },
    "leaves pages without video untouched": async ({page, origins}) => {
        await page.goto(`${origins.site}/empty`)
        await sleep(1_500)
        assert.equal(await page.$("datload-video-overlay"), null)
    },
    "shows the settings, with the signature": async ({page, screenshot, extensionId}) => {
        const root = `chrome-extension://${extensionId}/src/entrypoint`
        for (const name of ["OptionUi", "BrowserAction"]) {
            await page.goto(`${root}/${name}/index.html`)
            const link = await page.waitForSelector('a[href="https://svdatcore.com"][rel=noopener]::-p-text(SV)')
            const signature = await link.evaluate(element => ({
                text: element.parentElement.textContent, line: getComputedStyle(element).textDecorationLine,
            }))
            assert.deepEqual(signature, {text: "Powered by SV\u00a0DATCORE", line: "none"})
            await page.evaluate(() => scrollTo(0, 0))
            await screenshot(name)
        }
    },
}
