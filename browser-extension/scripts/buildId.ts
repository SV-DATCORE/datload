import {createHash} from "crypto";
import {readdirSync, readFileSync, statSync} from "fs";
import {join} from "path";

function listFiles(root: string, path: string): string[] {
    if (!statSync(join(root, path)).isDirectory()) {
        return [path]
    }
    return readdirSync(join(root, path)).sort().flatMap(name => listFiles(root, `${path}/${name}`))
}

/**
 * Identifies the code of a build, even when the version number did not change.
 * The installed extension compares it with the one in its folder to know that it has to reload.
 *
 * @param inputs files and folders that the build is made of
 * @param variant what makes two builds of the same sources different
 */
export function computeBuildId(root: string, inputs: string[], variant: string): string {
    const hash = createHash("sha256").update(variant)
    for (const path of inputs.flatMap(input => listFiles(root, input))) {
        const content = readFileSync(join(root, path))
        hash.update(`\0${path}\0${content.length}\0`).update(content)
    }
    return hash.digest("hex").slice(0, 16)
}
