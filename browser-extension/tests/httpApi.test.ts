import {afterEach, beforeEach, describe, expect, it, vi} from "vitest"
import {HttpApiError, NetworkError} from "~/backend/BackendError"
import {createHttpApiClient} from "~/backend/HttpApi"
import {AddDownloadRequestWithExtraInfo} from "~/interfaces/AddDownloadRequestWithExtraInfo"

const config = vi.hoisted(() => ({apiKey: ""}))
vi.mock("~/configs/Config", () => ({getLatestConfig: () => config}))

const REQUEST: AddDownloadRequestWithExtraInfo = {
    downloadRequest: {requestId: "1", items: [], options: {silentAdd: false, silentStart: false}},
    extraInfo: {tabId: 1},
}

interface Answer {
    delay: number
    status?: number
}

/** An app that takes some time to answer, as the real one does. */
function startApp(answers: Record<string, Answer>): string[] {
    const received: string[] = []
    vi.stubGlobal("fetch", vi.fn((url: string, {signal}: RequestInit) => {
        const path = new URL(url).pathname.slice(1)
        const {delay, status = 200} = answers[path]
        received.push(path)
        return new Promise<Response>((resolve, reject) => {
            setTimeout(() => resolve(new Response("", {status})), delay)
            signal?.addEventListener("abort", () => reject(new DOMException("aborted", "AbortError")))
        })
    }))
    return received
}

/** The result or the error, once every timer has run. */
async function settle<T>(promise: Promise<T>): Promise<T | unknown> {
    const settled = promise.catch((error: unknown) => error)
    await vi.runAllTimersAsync()
    return settled
}

describe("HttpApi", () => {
    beforeEach(() => {
        vi.useFakeTimers()
        config.apiKey = ""
    })
    afterEach(() => {
        vi.useRealTimers()
        vi.unstubAllGlobals()
    })

    it("waits for an app that needs some time to take the download", async () => {
        const received = startApp({ping: {delay: 200}, add: {delay: 3_000}})

        expect(await settle(createHttpApiClient(15151).addDownload(REQUEST))).toBe(true)
        expect(received).toEqual(["ping", "add"])
    })

    it("sends nothing to an app that does not answer, so another way cannot add it twice", async () => {
        const received = startApp({ping: {delay: 60_000}, add: {delay: 0}})

        expect(await settle(createHttpApiClient(15151).addDownload(REQUEST))).toBeInstanceOf(NetworkError)
        expect(received).toEqual(["ping"])
    })

    it("gives up quickly when only asked whether the app is there", async () => {
        startApp({ping: {delay: 60_000}})
        const startedAt = Date.now()

        const result = createHttpApiClient(15151).ping().catch((error: unknown) => error)
        await vi.advanceTimersToNextTimerAsync()

        expect(await result).toBeInstanceOf(NetworkError)
        expect(Date.now() - startedAt).toBeLessThanOrEqual(2_000)
    })

    it("reports an app that refuses the key", async () => {
        config.apiKey = "wrong"
        startApp({ping: {delay: 0, status: 401}, add: {delay: 0}})

        expect(await settle(createHttpApiClient(15151).addDownload(REQUEST))).toBeInstanceOf(HttpApiError)
        expect(vi.mocked(fetch).mock.calls[0][1]?.headers).not.toEqual({})
    })

    it("reports an unreachable app", async () => {
        vi.stubGlobal("fetch", vi.fn(() => Promise.reject(new TypeError("Failed to fetch"))))

        expect(await settle(createHttpApiClient(15151).ping())).toBeInstanceOf(NetworkError)
    })

    it("does not hide an unexpected error", async () => {
        const unexpected = new Error("boom")
        vi.stubGlobal("fetch", vi.fn(() => Promise.reject(unexpected)))

        expect(await settle(createHttpApiClient(15151).ping())).toBe(unexpected)
    })
})
