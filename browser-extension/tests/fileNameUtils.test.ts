import {describe, expect, it} from "vitest";
import {sanitizeFileName} from "~/utils/FileNameUtils";

describe("sanitizeFileName", () => {
    it("keeps ordinary titles, accents included", () => {
        expect(sanitizeFileName("Été à Montréal")).toBe("Été à Montréal")
    })
    it("replaces path separators so a page title cannot choose a folder", () => {
        expect(sanitizeFileName("../../Startup\\evil")).not.toMatch(/[\\/]/)
    })
    it("replaces characters Windows refuses", () => {
        expect(sanitizeFileName('a<b>c:d"e|f?g*h')).toBe("a_b_c_d_e_f_g_h")
    })
    it("removes control characters and collapses spaces", () => {
        expect(sanitizeFileName("a\u0000b\n\t  c")).toBe("a b c")
    })
    it("removes characters that reverse the displayed text", () => {
        expect(sanitizeFileName("video‮gpj.exe")).toBe("videogpj.exe")
    })
    it("drops leading and trailing dots and spaces", () => {
        expect(sanitizeFileName(" ..name.. ")).toBe("name")
    })
    it("escapes names reserved by Windows", () => {
        expect(sanitizeFileName("CON")).toBe("_CON")
        expect(sanitizeFileName("lpt1")).toBe("_lpt1")
    })
    it("limits the length without cutting a surrogate pair", () => {
        const result = sanitizeFileName("😀".repeat(300))
        expect([...result].length).toBeLessThanOrEqual(120)
        expect(result.endsWith("😀")).toBe(true)
    })
    it("falls back when nothing is left", () => {
        expect(sanitizeFileName("...")).toBe("video")
    })
})
