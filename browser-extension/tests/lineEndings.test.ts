import {existsSync, readdirSync, readFileSync, statSync} from "fs";
import {join, resolve} from "path";
import {describe, expect, it} from "vitest";

const ROOT = resolve(__dirname, "..")
// everything that ends up in the package, or in its build id
const INPUTS = [
    "src", "public", "scripts", "package.json", "package-lock.json", "vite.config.ts", "tailwind.config.ts",
    "postcss.config.js", "tsconfig.json", "LICENSE", "NOTICE",
]

function listFiles(path: string): string[] {
    if (!statSync(join(ROOT, path)).isDirectory()) {
        return [path]
    }
    return readdirSync(join(ROOT, path)).flatMap(name => listFiles(`${path}/${name}`))
}

const hasWindowsLineEnding = (path: string) => {
    const content = readFileSync(join(ROOT, path))
    return !content.includes(0) && content.includes("\r\n")
}

/**
 * Mozilla builds the extension again from the source archive, and must get the same files.
 * Windows line endings change the build id, and therefore the package.
 */
describe("line endings", () => {
    it("reads files that exist", () => {
        expect(INPUTS.filter(path => !existsSync(join(ROOT, path)))).toEqual([])
    })
    it("are the same on every computer", () => {
        expect(INPUTS.flatMap(listFiles).filter(hasWindowsLineEnding)).toEqual([])
    })
})
