import {describe, expect, it} from "vitest";
import {hasDownloadableAnswer} from "~/media/MediaRequest";

describe("hasDownloadableAnswer", () => {
    it.each([200, 206, 304])("accepts an answer %i", statusCode => {
        expect(hasDownloadableAnswer({method: "GET", statusCode})).toBe(true)
    })
    it.each([302, 403, 404, 500])("refuses an answer %i", statusCode => {
        expect(hasDownloadableAnswer({method: "GET", statusCode})).toBe(false)
    })
    it.each(["OPTIONS", "HEAD", "POST"])("refuses %s requests, their headers cannot be used again", method => {
        expect(hasDownloadableAnswer({method, statusCode: 200})).toBe(false)
    })
})
