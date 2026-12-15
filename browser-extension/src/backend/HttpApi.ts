import isNetworkError from "is-network-error";
import {HttpApiError, NetworkError} from "~/backend/BackendError";
import {IAppApi} from "~/backend/IAppApi";
import {getLatestConfig} from "~/configs/Config";
import {AddDownloadRequestWithExtraInfo} from "~/interfaces/AddDownloadRequestWithExtraInfo";
import Constants from "~/utils/Constants";
import {isNullOrBlank} from "~/utils/StringUtils";

// the app answers a ping in a few milliseconds, or a few hundred right after its start
const PING_TIMEOUT_MS = 1_500
// its first download takes longer: giving up too early would report a failure for a download that was added
const ADD_DOWNLOAD_TIMEOUT_MS = 10_000

export function createHttpApiClient(
    port: number,
    basePath: string = "",
): HttpApi {
    return new HttpApi(
        `http://localhost:${port}/${basePath}`
    )
}

export class HttpApi implements IAppApi {
    constructor(private apiUrl: string) {
    }

    private async request(path: string, payload: unknown, timeoutMs: number): Promise<Response> {
        const controller = new AbortController()
        const id = setTimeout(() => controller.abort(), timeoutMs)
        let response: Response
        try {
            response = await fetch(this.apiUrl + path, {
                method: "POST",
                headers: getAuthHeaders(),
                body: JSON.stringify(payload),
                signal: controller.signal,
            })
        } catch (e: unknown) {
            if (isNetworkError(e) || controller.signal.aborted) {
                throw new NetworkError()
            }
            throw e
        } finally {
            clearTimeout(id)
        }
        if (!response.ok) {
            throw new HttpApiError(response)
        }
        return response
    }

    /** The ping finds out quickly that the app is closed, so that another way of reaching it can be tried. */
    async addDownload(request: AddDownloadRequestWithExtraInfo): Promise<boolean> {
        await this.ping()
        await this.request("add", request.downloadRequest, ADD_DOWNLOAD_TIMEOUT_MS)
        return true
    }

    async ping(): Promise<boolean> {
        await this.request("ping", null, PING_TIMEOUT_MS)
        return true
    }
}

function getAuthHeaders(): Record<string, string> {
    const {apiKey} = getLatestConfig()
    return isNullOrBlank(apiKey) ? {} : {[Constants.authHeaderName]: apiKey}
}
