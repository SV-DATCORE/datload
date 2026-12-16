import {defineConfig, PluginOption} from "vite";
import react from "@vitejs/plugin-react";
import webExtension from "@samrum/vite-plugin-web-extension";
import {readFileSync} from "fs";
import path from "path";
import { getManifest } from "./src/manifest/manifest";
import {getExtensionBrowserTarget, isStoreBuild} from "./src/utils/ExtensionInfo";
import EnvironmentPlugin from "vite-plugin-environment";
import {computeBuildId} from "./scripts/buildId";
import {BUILD_ID_FILE} from "./src/background/update/SelfReload";

const PACKAGE_NAME = `${getExtensionBrowserTarget()}${isStoreBuild() ? "-store" : ""}`
const BUILD_INPUTS = [
  "src", "public", "package.json", "package-lock.json", "vite.config.ts", "tailwind.config.ts", "postcss.config.js",
  "tsconfig.json", "LICENSE", "NOTICE",
]
// read by EnvironmentPlugin, which puts it in the code
process.env.EXTENSION_BUILD_ID = computeBuildId(__dirname, BUILD_INPUTS, PACKAGE_NAME)

/** The running extension compares this file with its own code to know that a new version is there. */
function addBuildIdFile(): PluginOption {
  return {
    name: "add-build-id-file",
    generateBundle() {
      this.emitFile({type: "asset", fileName: BUILD_ID_FILE, source: process.env.EXTENSION_BUILD_ID});
    },
  };
}

/** The Apache license asks to give both files to everyone who receives the extension. */
function addLicenseFiles(): PluginOption {
  return {
    name: "add-license-files",
    generateBundle() {
      for (const fileName of ["LICENSE", "NOTICE"]) {
        this.emitFile({
          type: "asset",
          fileName: `${fileName}.txt`,
          source: readFileSync(path.resolve(__dirname, fileName), "utf8"),
        });
      }
    },
  };
}

// https://vitejs.dev/config/
export default defineConfig(() => {
  return {
    build:{
      // the desktop app builds its own copy, out of this folder
      outDir: process.env.EXTENSION_OUT_DIR ?? `dist/${PACKAGE_NAME}`,
      emptyOutDir: true,
    },
    resolve: {
      alias: {
        "~": path.resolve(__dirname, "./src"),
      },
    },
    plugins: [
      react(),
      EnvironmentPlugin(['EXTENSION_TARGET', 'EXTENSION_BUILD_ID']),
      addLicenseFiles(),
      addBuildIdFile(),
      webExtension({
        manifest: getManifest(),
          additionalInputs: {
              // opened by the extension itself, no need to expose it to websites
              html: [{
                  fileName: "src/entrypoint/DeeplinkPage/index.html",
                  webAccessible: false,
              }],
          },
      }) as PluginOption,
    ],
  };
});
