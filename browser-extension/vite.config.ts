import {defineConfig, PluginOption} from "vite";
import react from "@vitejs/plugin-react";
import webExtension from "@samrum/vite-plugin-web-extension";
import {readFileSync} from "fs";
import path from "path";
import { getManifest } from "./src/manifest/manifest";
import {getExtensionBrowserTarget, isStoreBuild} from "./src/utils/ExtensionInfo";
import EnvironmentPlugin from "vite-plugin-environment";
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
      outDir: `dist/${getExtensionBrowserTarget()}${isStoreBuild() ? "-store" : ""}`
    },
    resolve: {
      alias: {
        "~": path.resolve(__dirname, "./src"),
      },
    },
    plugins: [
      react(),
      EnvironmentPlugin(['EXTENSION_TARGET']),
      addLicenseFiles(),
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
