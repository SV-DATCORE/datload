import {build} from "esbuild";
import {readFileSync} from "node:fs";
import path from "node:path";
import {defineConfig, type Plugin} from "vite";
import react from "@vitejs/plugin-react";
import {getManifest} from "./src/manifest/manifest.ts";
import {getExtensionBrowserTarget, isStoreBuild} from "./src/utils/ExtensionInfo.ts";
import {computeBuildId} from "./scripts/buildId.ts";
import {BUILD_ID_FILE} from "./src/background/update/SelfReload.ts";

const target = getExtensionBrowserTarget()
const variant = `${target}${isStoreBuild() ? "-store" : ""}`
const buildInputs = [
    "src", "public", "package.json", "package-lock.json", "vite.config.ts", "tailwind.config.ts", "postcss.config.js",
    "tsconfig.json", "LICENSE", "NOTICE",
]
const define = {
    "process.env.EXTENSION_TARGET": JSON.stringify(target),
    "process.env.EXTENSION_STORE_BUILD": JSON.stringify(String(isStoreBuild())),
}

/** Classic background and content scripts cannot import shared chunks. Bundle each as a standalone file. */
function extensionFiles(): Plugin {
    return {
        name: "datload-extension",
        async buildStart() {
            const manifest = getManifest()
            const background = manifest.manifest_version === 3
                ? [manifest.background!.service_worker!]
                : manifest.background!.scripts!
            const scripts = [...background, ...manifest.content_scripts!.flatMap(script => script.js!)]
            const buildId = computeBuildId(import.meta.dirname, buildInputs, variant)
            const result = await build({
                entryPoints: scripts.map(file => file.replace(/\.js$/, ".ts")),
                outbase: ".",
                outdir: "dist",
                bundle: true,
                write: false,
                metafile: true,
                format: "iife",
                target: ["chrome120", "firefox142"],
                minify: this.meta.watchMode === false,
                legalComments: "inline",
                define: {...define, "process.env.EXTENSION_BUILD_ID": JSON.stringify(buildId)},
            })
            for (const input of Object.keys(result.metafile.inputs)) {
                this.addWatchFile(path.resolve(input))
            }
            for (const file of result.outputFiles) {
                const fileName = path.relative("dist", file.path).split(path.sep).join("/")
                this.emitFile({type: "asset", fileName, source: file.contents})
            }
            this.emitFile({type: "asset", fileName: "manifest.json", source: JSON.stringify(manifest, null, 2)})
            this.emitFile({type: "asset", fileName: BUILD_ID_FILE, source: buildId})
            for (const file of ["LICENSE", "NOTICE"]) {
                this.emitFile({type: "asset", fileName: `${file}.txt`, source: readFileSync(file, "utf8")})
            }
        },
    }
}

export default defineConfig({
    define,
    build: {
        outDir: process.env.EXTENSION_OUT_DIR ?? `dist/${variant}`,
        emptyOutDir: true,
        rolldownOptions: {
            input: [
                "src/entrypoint/BrowserAction/index.html",
                "src/entrypoint/OptionUi/index.html",
                "src/entrypoint/DeeplinkPage/index.html",
            ],
            output: {
                codeSplitting: {
                    groups: [
                        {
                            name: "vendor-react",
                            test: /node_modules[\\/](react|react-dom|scheduler)[\\/]/,
                        },
                    ],
                },
            },
        },
    },
    resolve: {alias: {"~": path.resolve(import.meta.dirname, "src")}},
    plugins: [react(), extensionFiles()],
})
