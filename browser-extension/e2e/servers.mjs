import {createReadStream} from "node:fs";
import {readFile, stat} from "node:fs/promises";
import {createServer} from "node:http";
import {extname, join, normalize} from "node:path";
import {setTimeout as sleep} from "node:timers/promises";

const SESSION_COOKIE = "session=e2e"
const TYPES = {".mp4": "video/mp4", ".m3u8": "application/vnd.apple.mpegurl", ".ts": "video/mp2t", ".m4s": "video/iso.segment", "": "application/vnd.apple.mpegurl"}

function listen(handler) {
    return new Promise(resolve => {
        const server = createServer((request, response) => {
            Promise.resolve(handler(request, response)).catch(error => {
                response.writeHead(500).end(String(error))
            })
        })
        server.listen(0, "127.0.0.1", () => resolve({server, port: server.address().port}))
    })
}

/** Like many video servers, it only answers to the player of the website: cookie and referrer are checked. */
export function startMediaServer(directory, origins) {
    return listen(async (request, response) => {
        const {pathname} = new URL(request.url, "http://media")
        const {referer = "", cookie = ""} = request.headers
        const isMember = referer.startsWith(origins.site) && cookie.includes(SESSION_COOKIE)
        // sandboxed players have no origin and send no referrer
        const isAllowed = isMember || referer.startsWith(origins.embed) || request.headers.origin === "null"
        const cors = {
            "Access-Control-Allow-Origin": request.headers.origin ?? "*",
            "Access-Control-Allow-Credentials": "true",
        }
        if (!isAllowed) {
            response.writeHead(403, cors).end("forbidden")
            return
        }
        const path = join(directory, normalize(pathname))
        const size = await stat(path).then(file => file.size, () => null)
        if (size === null) {
            response.writeHead(404, cors).end()
            return
        }
        const headers = {...cors, "Content-Type": TYPES[extname(path)], "Accept-Ranges": "bytes"}
        const range = /^bytes=(\d+)-(\d*)$/.exec(request.headers.range ?? "")
        if (!range) {
            response.writeHead(200, {...headers, "Content-Length": size})
            createReadStream(path).pipe(response)
            return
        }
        const start = Number(range[1])
        const end = range[2] ? Math.min(Number(range[2]), size - 1) : size - 1
        response.writeHead(206, {
            ...headers, "Content-Range": `bytes ${start}-${end}/${size}`, "Content-Length": end - start + 1,
        })
        createReadStream(path, {start, end}).pipe(response)
    })
}

/** A port where nothing listens, as when the desktop app is closed. */
export async function findClosedPort() {
    const {server, port} = await listen(() => undefined)
    await new Promise(resolve => server.close(resolve))
    return port
}

/**
 * Also remembers the paths that were requested.
 * @param {() => Record<string, string>} getPages
 */
export async function startSite(getPages) {
    const requests = []
    const {server, port} = await listen(async (request, response) => {
        const {pathname} = new URL(request.url, "http://site")
        requests.push(pathname)
        if (pathname === "/book.zip") {
            response.writeHead(200, {
                "Content-Type": "application/zip", "Content-Length": 16 * 65536,
                "Content-Disposition": 'attachment; filename="book.zip"',
            })
            for (let index = 0; index < 16 && !response.destroyed; index++) {
                response.write(Buffer.alloc(65536, index))
                await sleep(80)
            }
            response.end()
            return
        }
        if (pathname === "/hls.js") {
            response.writeHead(200, {"Content-Type": "text/javascript"})
            response.end(await readFile(new URL("../node_modules/hls.js/dist/hls.min.js", import.meta.url)))
            return
        }
        const body = getPages()[pathname]
        response.writeHead(body ? 200 : 404, {
            "Content-Type": "text/html; charset=utf-8", "Referrer-Policy": "no-referrer-when-downgrade", "Set-Cookie": `${SESSION_COOKIE}; HttpOnly`,
        })
        response.end(body && `<!doctype html><meta charset="utf-8"><title>Film d’été : essai</title>
            <style>body{margin:0;background:#ddd}video,iframe{display:block;margin:40px;width:640px;height:360px;border:0}</style>${body}`)
    })
    return {server, port, requests}
}

/** Stands in for the desktop app and remembers what the extension sends. */
export async function startFakeApp() {
    const received = []
    const reply = {status: 200, delay: 0}
    const {server, port} = await listen(async (request, response) => {
        if (reply.status === 0) {
            response.destroy()
            return
        }
        const chunks = []
        for await (const chunk of request) {
            chunks.push(chunk)
        }
        if (request.url === "/add") {
            received.push(JSON.parse(Buffer.concat(chunks).toString()))
            await sleep(reply.delay)
            response.writeHead(reply.status).end("reply")
            return
        }
        response.writeHead(200).end(request.url === "/ping" ? "pong" : "OK")
    })
    return {server, port, received, reply}
}
