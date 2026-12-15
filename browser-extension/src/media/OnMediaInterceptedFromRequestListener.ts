import {InterceptedMediaResult} from "~/linkgrabber/LinkGrabberResponse";

export interface OnMediaInterceptedFromRequestListener {
    onMediaDetected(
        tabId: number,
        frameId: number,
        mediaResult: InterceptedMediaResult,
    ): void
}
