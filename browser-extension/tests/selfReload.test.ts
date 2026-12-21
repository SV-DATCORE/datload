import {beforeEach, describe, expect, it, vi} from "vitest";
import {SelfReload, SelfReloadOptions} from "~/background/update/SelfReload";

const OLD = "old-build"
const NEW = "new-build"

describe("self reload", () => {
    let filesOnDisk: Record<string, string>
    let lastTarget: string | null
    let reload: SelfReloadOptions["reload"]

    const create = (overrides: Partial<SelfReloadOptions> = {}) => new SelfReload({
        runningBuildId: OLD,
        readFile: async name => filesOnDisk[name] ?? null,
        reload,
        getLastTarget: async () => lastTarget,
        setLastTarget: async id => {
            lastTarget = id
        },
        waitForCopyToSettle: async () => undefined,
        ...overrides,
    })

    beforeEach(() => {
        filesOnDisk = {"build-id.txt": OLD, "manifest.json": "{}"}
        lastTarget = null
        reload = vi.fn()
    })

    it("stays as it is while the files do not change", async () => {
        await create().check()
        expect(reload).not.toHaveBeenCalled()
    })

    it("reloads when the files of another version are there", async () => {
        filesOnDisk["build-id.txt"] = `${NEW}\n`
        await create().check()
        expect(reload).toHaveBeenCalledOnce()
        expect(lastTarget).toBe(NEW)
    })

    it("remembers the version before it reloads, nothing runs after", async () => {
        filesOnDisk["build-id.txt"] = NEW
        await create({reload: () => expect(lastTarget).toBe(NEW)}).check()
        expect(lastTarget).toBe(NEW)
    })

    it("does not reload again and again when the browser keeps the old code", async () => {
        filesOnDisk["build-id.txt"] = NEW
        lastTarget = NEW
        await create().check()
        expect(reload).not.toHaveBeenCalled()
    })

    it("reloads for the version that comes after a failed one", async () => {
        filesOnDisk["build-id.txt"] = "newer-build"
        lastTarget = NEW
        await create().check()
        expect(reload).toHaveBeenCalledOnce()
    })

    it("can come back later to a build that it already reloaded for", async () => {
        lastTarget = NEW
        const selfReload = create()
        await selfReload.check()
        filesOnDisk["build-id.txt"] = NEW
        await selfReload.check()
        expect(reload).toHaveBeenCalledOnce()
    })

    it.each([
        ["the folder is being emptied", {}],
        ["the id is empty", {"build-id.txt": "  ", "manifest.json": "{}"}],
        ["the manifest is missing", {"build-id.txt": NEW}],
        ["the manifest is half written", {"build-id.txt": NEW, "manifest.json": "{\"name\":"}],
    ])("waits when %s", async (_, files) => {
        filesOnDisk = files as Record<string, string>
        await create().check()
        expect(reload).not.toHaveBeenCalled()
    })

    it("waits when the files are still changing", async () => {
        filesOnDisk["build-id.txt"] = NEW
        await create({
            waitForCopyToSettle: async () => {
                filesOnDisk["build-id.txt"] = "newer-build"
            },
        }).check()
        expect(reload).not.toHaveBeenCalled()
    })

    it("survives a folder that cannot be read", async () => {
        const check = create({readFile: () => Promise.reject(new Error("gone"))}).check()
        await expect(check).resolves.toBeUndefined()
        expect(reload).not.toHaveBeenCalled()
    })

    it("does not start a check while another one waits", async () => {
        filesOnDisk["build-id.txt"] = NEW
        let finishWaiting = () => {
        }
        const selfReload = create({
            waitForCopyToSettle: () => new Promise(resolve => {
                finishWaiting = () => resolve(undefined)
            }),
        })
        const first = selfReload.check()
        await selfReload.check()
        await vi.waitFor(() => finishWaiting())
        await new Promise(resolve => setTimeout(resolve))
        finishWaiting()
        await first
        expect(reload).toHaveBeenCalledOnce()
    })
})
