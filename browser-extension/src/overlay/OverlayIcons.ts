const SVG_NAMESPACE = "http://www.w3.org/2000/svg"

const ICON_PATHS = {
    download: ["M12 4v11", "M7 10.5 12 15.5 17 10.5", "M5 20h14"],
    chevron: ["M7 10l5 5 5-5"],
    spinner: ["M12 3a9 9 0 1 0 9 9"],
    check: ["M5 12.5 10 17.5 19 7.5"],
    unavailable: ["M12 4v11", "M7 10.5 12 15.5 17 10.5", "M5 20h14", "M4 4l16 16"],
    warning: ["M12 5v9", "M12 18.5v.5"],
} as const

export type IconName = keyof typeof ICON_PATHS

/** Decorative: the control that holds the icon always has a text of its own. */
export function createIcon(name: IconName): SVGSVGElement {
    const svg = document.createElementNS(SVG_NAMESPACE, "svg")
    svg.setAttribute("viewBox", "0 0 24 24")
    svg.setAttribute("aria-hidden", "true")
    svg.setAttribute("class", `icon icon-${name}`)
    for (const definition of ICON_PATHS[name]) {
        const path = document.createElementNS(SVG_NAMESPACE, "path")
        path.setAttribute("d", definition)
        svg.append(path)
    }
    return svg
}
