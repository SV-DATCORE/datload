package com.svdatcore.datload.shared.util.downloaderror.definederrors

import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorMapper
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorMapper.Companion.createErrorReason
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorReason
import com.svdatcore.core.downloader.connection.proxy.ProxyScriptException
import com.svdatcore.core.util.compose.asStringSource

object ProxyScriptDownloadErrorMapper : DownloadErrorMapper {
    override fun accept(throwable: Throwable): Boolean {
        return throwable is ProxyScriptException
    }

    override fun getReason(throwable: Throwable): DownloadErrorReason {
        // the torrents stop for the same reason, with the same texts
        return createErrorReason(
            title = Res.string.torrent_error_proxy_unknown_title.asStringSource().getString(),
            description = Res.string.torrent_error_proxy_unknown_description.asStringSource().getString(),
            suggestion = Res.string.torrent_error_proxy_unknown_suggestion.asStringSource().getString(),
            throwable = throwable,
        )
    }
}
