function toInteger(value: string): number {
    const numeric = Number(value)
    if (!Number.isFinite(numeric)) {
        return 0
    }
    return Math.trunc(numeric) || 0
}

export function getContentLength(headers: Headers): number | null {
    const x = headers.get("content-length")
    if (x == null) {
        return null
    }
    return toInteger(x)
}

export function getContentType(headers: Headers): string | null {
    return headers.get("content-type")
}

export function getContentDisposition(headers: Headers): string | null {
    return headers.get("content-disposition")
}