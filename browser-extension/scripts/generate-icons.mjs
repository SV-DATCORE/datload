// Draws the icons of the extension from the logo of Datload: npm run icons
import {mkdir, readFile, rm, readdir} from "node:fs/promises";
import puppeteer from "puppeteer-core";
import {findBrowser} from "./findBrowser.mjs";

const ICON_SIZES = [16, 32, 48, 96, 128]
const LOGO = new URL("../assets/logo.svg", import.meta.url)
const ICONS = new URL("../public/icons/", import.meta.url)

const logo = (await readFile(LOGO, "utf8")).replace(/ width="512" height="512"/, "")
await mkdir(ICONS, {recursive: true})
for (const oldIcon of await readdir(ICONS)) {
    await rm(new URL(oldIcon, ICONS))
}

const browser = await puppeteer.launch({executablePath: findBrowser("edge"), headless: true})
try {
    const page = await browser.newPage()
    for (const size of ICON_SIZES) {
        await page.setViewport({width: size, height: size})
        await page.setContent(`<style>body{margin:0}svg{display:block;width:100vw;height:100vh}</style>${logo}`)
        const path = decodeURIComponent(new URL(`icon-${size}.png`, ICONS).pathname).replace(/^\/([A-Z]:)/i, "$1")
        await page.screenshot({path, omitBackground: true})
    }
} finally {
    await browser.close()
}
