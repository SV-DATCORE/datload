import {beforeEach, describe, expect, it, vi} from "vitest";
import {sendMessage} from "webext-bridge/background";
import {showAlertInCurrentTab} from "~/utils/DialogUtil";
import {fakeBrowser} from "./fakeBrowser";

vi.mock("webext-bridge/background", () => ({sendMessage: vi.fn()}))

describe("alert about a download", () => {
    const query = vi.mocked(fakeBrowser.tabs.query)

    beforeEach(() => {
        vi.clearAllMocks()
        query.mockResolvedValue([{id: 1}])
    })

    it("appears in the tab where the user asked for it", async () => {
        await showAlertInCurrentTab("closed", 8)
        expect(sendMessage).toHaveBeenCalledWith("show_alert", "closed", {tabId: 8, context: "content-script"})
    })
    it.each([undefined, -1])("appears in the window used last when the tab is unknown (%s)", async tabId => {
        await showAlertInCurrentTab("closed", tabId)
        expect(query).toHaveBeenCalledWith({active: true, lastFocusedWindow: true})
        expect(sendMessage).toHaveBeenCalledWith("show_alert", "closed", {tabId: 1, context: "content-script"})
    })
})
