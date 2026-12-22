import {expect, it, vi} from "vitest";
import {onMessage} from "webext-bridge/background";
import BackgroundEntry from "~/background/background";
import {getHeadersForUrls} from "~/background/actions";

vi.mock("webext-bridge/background", () => ({onMessage: vi.fn(), sendMessage: vi.fn()}))
vi.mock("~/backend/Backend", () => ({boot: vi.fn()}))
vi.mock("~/background/actions", () => ({addDownload: vi.fn(), getHeadersForUrls: vi.fn(async () => [])}))
vi.mock("~/background/overlay/BootOverlay", () => ({bootOverlay: vi.fn()}))
vi.mock("~/linkgrabber/LinkGrabber", () => ({redirectDownloadLinksToMe: vi.fn()}))
vi.mock("~/contextmenus/ContextMenus", () => ({initializeOptions: () => () => undefined}))
vi.mock("~/utils/extension-api", () => ({keepListeningToEvents: () => () => undefined}))

it("looks up the cookies of a selection for the tab that asks", async () => {
    await BackgroundEntry.create().start()
    const [, answer] = vi.mocked(onMessage).mock.calls.find(([id]) => id === "get_headers")!
    await answer({data: ["https://site.test/a.zip"], sender: {tabId: 6, context: "content-script"}} as never)
    expect(getHeadersForUrls).toHaveBeenCalledWith(["https://site.test/a.zip"], 6)
})
