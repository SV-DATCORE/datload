import {describe, expect, it} from "vitest";
import {getButtonPosition} from "~/overlay/OverlayPosition";

const viewport = {width: 1280, height: 720}

describe("getButtonPosition", () => {
    it("puts the button in the top right corner of the video", () => {
        expect(getButtonPosition({left: 100, top: 50, width: 640, height: 360}, viewport))
            .toEqual({x: 100 + 640 - 12, y: 50 + 12})
    })
    it("skips videos that are too small to be real players", () => {
        expect(getButtonPosition({left: 0, top: 0, width: 100, height: 60}, viewport)).toBeNull()
    })
    it("skips videos outside of the visible area", () => {
        expect(getButtonPosition({left: 0, top: -400, width: 640, height: 360}, viewport)).toBeNull()
        expect(getButtonPosition({left: 0, top: 800, width: 640, height: 360}, viewport)).toBeNull()
        expect(getButtonPosition({left: 1300, top: 0, width: 640, height: 360}, viewport)).toBeNull()
    })
    it("stays visible while the top of the video is scrolled away", () => {
        expect(getButtonPosition({left: 0, top: -100, width: 640, height: 360}, viewport)).toEqual({x: 628, y: 12})
    })
    it("stays visible when the video is wider than the window", () => {
        expect(getButtonPosition({left: 0, top: 0, width: 2000, height: 600}, viewport)?.x).toBe(1280 - 12)
    })
    it("disappears when only a thin strip is left", () => {
        expect(getButtonPosition({left: 0, top: -330, width: 640, height: 360}, viewport)).toBeNull()
    })
})
