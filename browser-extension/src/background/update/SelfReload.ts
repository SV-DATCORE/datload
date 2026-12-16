/** Written next to the manifest by every build, see vite.config.ts. */
export const BUILD_ID_FILE = "build-id.txt"
const MANIFEST_FILE = "manifest.json"

export interface SelfReloadOptions {
    /** Build the running code comes from. */
    runningBuildId: string
    /** Content of a file of the extension as it is on the disk now, or null when it is not there. */
    readFile: (name: string) => Promise<string | null>
    reload: () => void
    /** Build that the last reload was made for. */
    getLastTarget: () => Promise<string | null>
    setLastTarget: (buildId: string | null) => Promise<void>
    waitForCopyToSettle: () => Promise<void>
}

/**
 * Browsers never look again at the files of an extension that does not come from a store.
 * This one does it by itself: when Datload puts a new version in the folder, it reloads.
 */
export class SelfReload {
    private isChecking = false
    private isLastTargetForgotten = false

    constructor(private readonly options: SelfReloadOptions) {
    }

    async check(): Promise<void> {
        if (this.isChecking) {
            return
        }
        this.isChecking = true
        try {
            const target = await this.findNewBuild()
            if (target !== null) {
                // first: nothing runs after the reload
                await this.options.setLastTarget(target)
                this.options.reload()
            }
        } catch (e) {
            console.log("can't check the files of the extension", e)
        } finally {
            this.isChecking = false
        }
    }

    private async findNewBuild(): Promise<string | null> {
        const installed = await this.readInstalledBuildId()
        if (installed === null) {
            return null
        }
        if (installed === this.options.runningBuildId) {
            await this.forgetLastTarget()
            return null
        }
        // a browser that keeps the old code after a reload would do it forever
        if (installed === await this.options.getLastTarget()) {
            return null
        }
        // an extension that reloads with half of its files is turned off by the browser
        await this.options.waitForCopyToSettle()
        const isSettled = installed === await this.readInstalledBuildId() && await this.isManifestComplete()
        return isSettled ? installed : null
    }

    /** The last reload worked: the same build may come back later, after a return to an older version. */
    private async forgetLastTarget(): Promise<void> {
        if (!this.isLastTargetForgotten) {
            await this.options.setLastTarget(null)
            this.isLastTargetForgotten = true
        }
    }

    private async readInstalledBuildId(): Promise<string | null> {
        const content = await this.options.readFile(BUILD_ID_FILE)
        return content?.trim() || null
    }

    private async isManifestComplete(): Promise<boolean> {
        const content = await this.options.readFile(MANIFEST_FILE)
        if (content === null) {
            return false
        }
        try {
            JSON.parse(content)
            return true
        } catch {
            return false
        }
    }
}
