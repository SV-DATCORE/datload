import {mkdirSync, mkdtempSync, rmSync, writeFileSync} from "fs";
import {tmpdir} from "os";
import {join} from "path";
import {afterEach, beforeEach, describe, expect, it} from "vitest";
import {computeBuildId} from "../scripts/buildId";

describe("build id", () => {
    let root: string

    beforeEach(() => {
        root = mkdtempSync(join(tmpdir(), "datload-build-id-"))
        mkdirSync(join(root, "src/nested"), {recursive: true})
        writeFileSync(join(root, "src/nested/a.ts"), "one")
        writeFileSync(join(root, "package.json"), "{}")
    })
    afterEach(() => rmSync(root, {recursive: true, force: true}))

    const compute = (variant = "chrome") => computeBuildId(root, ["src", "package.json"], variant)

    it("is the same for the same sources", () => {
        expect(compute()).toBe(compute())
        expect(compute()).toMatch(/^[0-9a-f]{16}$/)
    })
    it("changes with the content of any file", () => {
        const before = compute()
        writeFileSync(join(root, "src/nested/a.ts"), "two")
        expect(compute()).not.toBe(before)
    })
    it("changes when a file is renamed", () => {
        const before = compute()
        rmSync(join(root, "src/nested/a.ts"))
        writeFileSync(join(root, "src/nested/b.ts"), "one")
        expect(compute()).not.toBe(before)
    })
    it("is different for each kind of package", () => {
        expect(compute("chrome")).not.toBe(compute("chrome-store"))
    })
})
