import {describe, expect, it, vi} from "vitest";
import {CompositeAppApi} from "~/backend/CompositeAppApi";
import type {IAppApi} from "~/backend/IAppApi";
import {
    defaultDownloadRequestOptions,
    isDownloadRequestOptionsNecessary,
} from "~/interfaces/DownloadRequestOptions";
import {getContentLength} from "~/utils/HeaderUtils";
import * as z from "~/utils/Zod";

describe("zero-eval schema helpers", () => {
    it("validates primitives, bounds, arrays, nullables, and catches", () => {
        const schema = z.object({
            name: z.string().max(4),
            port: z.int().min(1024).max(65535).catch(15151),
            tags: z.array(z.string()).catch(["a"]),
            note: z.string().nullable().catch(null),
            flag: z.boolean(),
            score: z.number(),
        })
        expect(schema.keyof().options).toEqual(["name", "port", "tags", "note", "flag", "score"])
        const parsed = schema.parse({
            name: "ok",
            port: 80,
            tags: [123],
            note: 42,
            flag: true,
            score: 1.5,
            extra: "stripped",
        })
        expect(parsed).toEqual({name: "ok", port: 15151, tags: ["a"], note: null, flag: true, score: 1.5})
        // Catch array defaults must be cloned so mutations never leak across parses.
        parsed.tags.push("mutated")
        expect(schema.parse({name: "ok", port: 15151, tags: null, note: null, flag: false, score: 0}).tags).toEqual(["a"])
        expect(schema.safeParse({name: "too-long", port: 15151, tags: [], note: null, flag: true, score: 0}).success).toBe(false)
        expect(schema.safeParse({name: "ok", port: 15151, tags: [], note: null, flag: true, score: Number.NaN}).success).toBe(false)
    })

    it("validates discriminated unions", () => {
        const union = z.discriminatedUnion("kind", [
            z.object({kind: z.literal("a"), value: z.string()}),
            z.object({kind: z.literal("b"), count: z.int()}),
        ])
        expect(union.safeParse({kind: "a", value: "hi"})).toEqual({success: true, data: {kind: "a", value: "hi"}})
        expect(union.safeParse({kind: "b", count: 3})).toEqual({success: true, data: {kind: "b", count: 3}})
        expect(union.safeParse({kind: "b", count: 3.5}).success).toBe(false)
        expect(union.safeParse({kind: "c"}).success).toBe(false)
        expect(union.safeParse(null).success).toBe(false)
    })
})

describe("lodash replacements", () => {
    it("parses Content-Length integers safely", () => {
        expect(getContentLength(new Headers())).toBeNull()
        expect(getContentLength(new Headers({"content-length": "1024"}))).toBe(1024)
        expect(getContentLength(new Headers({"content-length": " 42.9 "}))).toBe(42)
        expect(getContentLength(new Headers({"content-length": "invalid"}))).toBe(0)
        expect(getContentLength(new Headers({"content-length": "Infinity"}))).toBe(0)
        expect(Object.is(getContentLength(new Headers({"content-length": "-0"})), 0)).toBe(true)
    })

    it("detects non-default download request options", () => {
        expect(isDownloadRequestOptionsNecessary({...defaultDownloadRequestOptions})).toBe(false)
        expect(isDownloadRequestOptionsNecessary({silentAdd: true, silentStart: false})).toBe(true)
        expect(isDownloadRequestOptionsNecessary({silentAdd: false, silentStart: true})).toBe(true)
    })

    it("exposes the error from the configured API in CompositeAppApi", async () => {
        const firstError = new Error("http failed")
        const secondError = new Error("native failed")
        const first: IAppApi = {addDownload: vi.fn().mockRejectedValue(firstError), ping: vi.fn().mockRejectedValue(firstError)}
        const second: IAppApi = {addDownload: vi.fn().mockRejectedValue(secondError), ping: vi.fn().mockRejectedValue(secondError)}
        await expect(new CompositeAppApi([first, second], second).ping()).rejects.toBe(secondError)
        await expect(new CompositeAppApi([first, second], first).ping()).rejects.toBe(firstError)
    })
})
