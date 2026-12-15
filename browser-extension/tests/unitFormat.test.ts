import {describe, expect, it} from "vitest";
import {formatBandwidth, formatSize} from "~/utils/UnitFormat";

const withPlainSpaces = (text: string): string => text.replace(/\s/g, " ")

describe("units", () => {
    it.each([
        [0, "0.0 kB"], [1_536, "1.5 kB"], [5 * 1024 ** 2, "5.0 MB"], [3 * 1024 ** 3, "3.0 GB"], [5_000 * 1024 ** 4, "5,000.0 TB"],
    ])("displays %d bytes", (bytes, text) => {
        expect(withPlainSpaces(formatSize(bytes, "en"))).toBe(text)
    })
    it("uses the language of the reader", () => {
        expect(withPlainSpaces(formatSize(5 * 1024 ** 2, "fr"))).toBe("5,0 Mo")
        expect(withPlainSpaces(formatBandwidth(2_540_000, "fr"))).toMatch(/^2,5 Mb/)
        expect(withPlainSpaces(formatBandwidth(2_540_000, "en"))).toMatch(/^2\.5 Mb/)
    })
})
