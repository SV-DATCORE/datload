import {afterEach, beforeEach, describe, expect, it, vi} from "vitest";
import {bootStoreHandover, HANDOVER_INTERVAL_MS} from "~/background/update/StoreHandover";
import {CHROME_STORE_EXTENSION_ID, UNPACKED_EXTENSION_ID} from "~/manifest/ExtensionIdentity";
import {fakeBrowser} from "./fakeBrowser";

const OTHER_EXTENSION_ID = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
const NOT_INSTALLED = new Error("Could not establish connection. Receiving end does not exist.")

describe("handover from the extension added by hand to the one of the store", () => {
    const {runtime, storage, management} = fakeBrowser
    const originalId = runtime.id
    let stop = () => {
    }

    beforeEach(() => {
        vi.useFakeTimers()
        runtime.sendMessage.mockReset()
        management.uninstallSelf.mockClear()
        storage.local.get.mockReset().mockResolvedValue({})
        storage.local.set.mockClear()
        runtime.onMessageExternal.clear()
        vi.spyOn(console, "log").mockImplementation(() => undefined)
    })
    afterEach(() => {
        stop()
        runtime.id = originalId
        vi.useRealTimers()
        vi.restoreAllMocks()
    })

    describe("added by hand", () => {
        beforeEach(() => {
            runtime.id = UNPACKED_EXTENSION_ID
        })

        it("stays while the one of the store is not there, and keeps looking for it", async () => {
            runtime.sendMessage.mockRejectedValue(NOT_INSTALLED)
            stop = bootStoreHandover()
            await vi.advanceTimersByTimeAsync(HANDOVER_INTERVAL_MS)
            expect(runtime.sendMessage).toHaveBeenCalledTimes(2)
            expect(management.uninstallSelf).not.toHaveBeenCalled()
        })

        it("gives its settings to the one of the store, then removes itself", async () => {
            storage.local.get.mockResolvedValue({port: 20000})
            runtime.sendMessage.mockResolvedValue({accepted: true})
            stop = bootStoreHandover()
            await vi.advanceTimersByTimeAsync(0)
            expect(runtime.sendMessage).toHaveBeenCalledWith(
                CHROME_STORE_EXTENSION_ID, {type: "datload-handover", settings: {port: 20000}})
            expect(management.uninstallSelf).toHaveBeenCalledOnce()
        })

        it("stays when the one of the store is too old to answer", async () => {
            runtime.sendMessage.mockResolvedValue(undefined)
            stop = bootStoreHandover()
            await vi.advanceTimersByTimeAsync(0)
            expect(management.uninstallSelf).not.toHaveBeenCalled()
        })

        it("does not answer to other extensions", () => {
            runtime.sendMessage.mockRejectedValue(NOT_INSTALLED)
            stop = bootStoreHandover()
            expect(runtime.onMessageExternal.emit({type: "datload-handover"}, {id: OTHER_EXTENSION_ID})).toEqual([])
        })

        it("stops when the extension closes", async () => {
            runtime.sendMessage.mockRejectedValue(NOT_INSTALLED)
            stop = bootStoreHandover()
            await vi.advanceTimersByTimeAsync(0)
            stop()
            runtime.sendMessage.mockClear()
            await vi.advanceTimersByTimeAsync(HANDOVER_INTERVAL_MS * 3)
            expect(runtime.sendMessage).not.toHaveBeenCalled()
        })
    })

    describe("from the store", () => {
        beforeEach(() => {
            runtime.id = CHROME_STORE_EXTENSION_ID
            stop = bootStoreHandover()
        })
        const receive = (message: unknown, senderId = UNPACKED_EXTENSION_ID) =>
            runtime.onMessageExternal.emit(message, {id: senderId})[0]

        it("never removes itself", async () => {
            await vi.advanceTimersByTimeAsync(HANDOVER_INTERVAL_MS * 2)
            expect(runtime.sendMessage).not.toHaveBeenCalled()
            expect(management.uninstallSelf).not.toHaveBeenCalled()
        })

        it("takes the settings of the one added by hand", async () => {
            const settings = {port: 20000, registeredFileTypes: ["zip"], registeredFileTypesVersion: 2}
            await expect(receive({type: "datload-handover", settings})).resolves.toEqual({accepted: true})
            expect(storage.local.set).toHaveBeenCalledWith(settings)
        })

        it("keeps the settings that the user has already changed here", async () => {
            storage.local.get.mockResolvedValue({port: 30000})
            await receive({type: "datload-handover", settings: {port: 20000, sendHeaders: false}})
            expect(storage.local.set).toHaveBeenCalledWith({sendHeaders: false})
        })

        it("leaves out what is not a setting", async () => {
            await receive({type: "datload-handover", settings: {lastReloadBuildId: "x", other: 1}})
            expect(storage.local.set).not.toHaveBeenCalled()
        })

        it("accepts a message without valid settings: only the copy matters then", async () => {
            await expect(receive({type: "datload-handover"})).resolves.toEqual({accepted: true})
            await expect(receive({type: "datload-handover", settings: "x"})).resolves.toEqual({accepted: true})
            expect(storage.local.set).not.toHaveBeenCalled()
        })

        it("ignores the other extensions and the other messages", () => {
            expect(receive({type: "datload-handover", settings: {port: 1}}, OTHER_EXTENSION_ID)).toBeUndefined()
            expect(receive({type: "something"})).toBeUndefined()
            expect(receive(null)).toBeUndefined()
            expect(storage.local.set).not.toHaveBeenCalled()
        })
    })
})
