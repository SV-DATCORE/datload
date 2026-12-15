const BYTES_PER_UNIT = 1024
const SIZE_UNITS = ["kilobyte", "megabyte", "gigabyte", "terabyte"] as const

/** The language of the browser is used unless another one is given. */
export function formatSize(bytes: number, locale?: string): string {
    const exponent = Math.min(
        Math.max(Math.floor(Math.log(Math.max(bytes, 1)) / Math.log(BYTES_PER_UNIT)), 1),
        SIZE_UNITS.length,
    )
    return formatUnit(bytes / BYTES_PER_UNIT ** exponent, SIZE_UNITS[exponent - 1], locale)
}

export function formatBandwidth(bitsPerSecond: number, locale?: string): string {
    return formatUnit(bitsPerSecond / 1_000_000, "megabit-per-second", locale)
}

function formatUnit(value: number, unit: string, locale?: string): string {
    return new Intl.NumberFormat(locale, {
        style: "unit", unit, unitDisplay: "short", minimumFractionDigits: 1, maximumFractionDigits: 1,
    }).format(value)
}
