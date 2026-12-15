// The button lives in a closed shadow root: pages cannot reach it, only the debugger can
const HOST = "datload-video-overlay"
const POLLING_MS = 100

export const sleep = milliseconds => new Promise(resolve => setTimeout(resolve, milliseconds))

export async function waitFor(description, check, timeout = 12_000) {
    const deadline = Date.now() + timeout
    for (;;) {
        const result = await check()
        if (result) {
            return result
        }
        if (Date.now() > deadline) {
            throw new Error(`Timed out: ${description}`)
        }
        await sleep(POLLING_MS)
    }
}

function findHosts(node) {
    const children = [...node.children ?? [], ...node.shadowRoots ?? [], node.contentDocument].filter(Boolean)
    const hosts = node.localName === HOST ? [node] : []
    return [...hosts, ...children.flatMap(findHosts)]
}

/** @returns visible elements of the overlay that match the selector, with their position and texts */
export async function findInOverlay(session, selector) {
    const {root} = await session.send("DOM.getDocument", {depth: -1, pierce: true})
    const found = []
    for (const host of findHosts(root)) {
        const {nodeIds} = await session.send("DOM.querySelectorAll", {nodeId: host.shadowRoots[0].nodeId, selector})
        for (const nodeId of nodeIds) {
            const box = await session.send("DOM.getBoxModel", {nodeId}).catch(() => null)
            if (!box || box.model.width === 0) {
                continue
            }
            const {object} = await session.send("DOM.resolveNode", {nodeId})
            const {result} = await session.send("Runtime.callFunctionOn", {
                objectId: object.objectId, returnByValue: true,
                functionDeclaration: "function() { return {text: this.textContent, label: this.getAttribute('aria-label'), expanded: this.getAttribute('aria-expanded')} }",
            })
            const [x1, y1, , , x2, y2] = box.model.border
            found.push({...result.value, x: (x1 + x2) / 2, y: (y1 + y2) / 2})
        }
    }
    return found
}

export async function waitForButtons(session, count) {
    return waitFor(`${count} download button(s)`, async () => {
        const buttons = await findInOverlay(session, ".trigger")
        return buttons.length === count && buttons
    })
}

export async function waitForMessage(session, text) {
    return waitFor(`message "${text}"`, async () => {
        const messages = await findInOverlay(session, "[role=status]")
        return messages.some(message => message.text.includes(text))
    })
}
