import {vi} from "vitest";

// the polyfill refuses to load outside of an extension
vi.mock("webextension-polyfill", async () => {
    const {fakeBrowser} = await import("./fakeBrowser");
    return {default: fakeBrowser};
});
