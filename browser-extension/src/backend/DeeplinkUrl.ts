import type {AddDownloadRequest} from "~/interfaces/AddDownloadRequest";

export function createAddDownloadDeeplink(request: AddDownloadRequest): string {
    const json = JSON.stringify(request);
    const encodedData = encodeURIComponent(json)
    return `datload://add?data=${encodedData}`
}
