import path from "path";
import {defineConfig} from "vitest/config";

export default defineConfig({
    resolve: {
        alias: {
            "~": path.resolve(import.meta.dirname, "./src"),
        },
    },
    test: {
        environment: "jsdom",
        env: {EXTENSION_TARGET: "chrome", EXTENSION_BUILD_ID: "test-build"},
        include: ["tests/**/*.test.ts"],
        setupFiles: ["tests/setup.ts"],
        coverage: {
            provider: "v8",
            // code written for Datload; the rest comes from the original extension, which has no tests
            include: [
                "src/overlay/**",
                "src/background/overlay/**",
                "src/background/update/**",
                "src/manifest/**",
                "src/media/**",
                "src/utils/FileNameUtils.ts",
                "src/utils/UnitFormat.ts",
                "src/configs/Config.ts",
                "src/backend/HttpApi.ts",
                "src/background/actions.ts",
                "src/linkgrabber/DownloadLinkInterceptor.ts",
                "src/contextmenus/ContextMenus.ts",
                "src/utils/LinkExtractor.ts",
            ],
            thresholds: {lines: 80, functions: 80, statements: 80, branches: 80},
        },
    },
});
