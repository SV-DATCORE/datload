interface AnsweredRequest {
    method: string
    statusCode: number
}

const NOT_MODIFIED = 304

/** False for errors and for the checks browsers send before a request: their headers cannot be used to download. */
export function hasDownloadableAnswer({method, statusCode}: AnsweredRequest): boolean {
    const isSuccess = statusCode >= 200 && statusCode < 300
    return method === "GET" && (isSuccess || statusCode === NOT_MODIFIED)
}
