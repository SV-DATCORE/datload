package com.svdatcore.datload.shared.torrent.ui

import com.svdatcore.core.resources.contracts.MyStringResource
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.compose.asStringSourceWithARgs
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.torrent.TorrentException
import com.svdatcore.datload.shared.torrent.TorrentFailure
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorMapper
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorMapper.Companion.createErrorReason
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorReason

object TorrentDownloadErrorMapper : DownloadErrorMapper {
    private class Texts(val title: MyStringResource, val description: MyStringResource, val suggestion: MyStringResource)

    override fun accept(throwable: Throwable): Boolean = throwable is TorrentException

    override fun getReason(throwable: Throwable): DownloadErrorReason {
        val texts = textsOf((throwable as TorrentException).failure)
        // only some of the descriptions have a place for it
        val detail = Res.string.torrent_error_unknown_description_createArgs(detail = throwable.message.orEmpty())
        return createErrorReason(
            title = texts.title.asStringSource().getString(),
            description = texts.description.asStringSourceWithARgs(detail).getString(),
            suggestion = texts.suggestion.asStringSource().getString(),
            throwable = throwable,
        )
    }

    private fun textsOf(failure: TorrentFailure): Texts = when (failure) {
        TorrentFailure.INVALID_LINK -> Texts(
            Res.string.torrent_error_invalid_link_title,
            Res.string.torrent_error_invalid_link_description,
            Res.string.torrent_error_invalid_link_suggestion,
        )

        TorrentFailure.INVALID_TORRENT -> Texts(
            Res.string.torrent_error_invalid_torrent_title,
            Res.string.torrent_error_invalid_torrent_description,
            Res.string.torrent_error_invalid_torrent_suggestion,
        )

        TorrentFailure.NO_PEERS -> Texts(
            Res.string.torrent_error_no_peers_title,
            Res.string.torrent_error_no_peers_description,
            Res.string.torrent_error_no_peers_suggestion,
        )

        TorrentFailure.TORRENT_FILE_UNREACHABLE -> Texts(
            Res.string.torrent_error_file_unreachable_title,
            Res.string.torrent_error_file_unreachable_description,
            Res.string.torrent_error_file_unreachable_suggestion,
        )

        TorrentFailure.ALREADY_DOWNLOADING -> Texts(
            Res.string.torrent_error_already_downloading_title,
            Res.string.torrent_error_already_downloading_description,
            Res.string.torrent_error_already_downloading_suggestion,
        )

        TorrentFailure.NOTHING_SELECTED -> Texts(
            Res.string.torrent_error_nothing_selected_title,
            Res.string.torrent_error_nothing_selected_description,
            Res.string.torrent_error_nothing_selected_suggestion,
        )

        TorrentFailure.DISK_FULL -> Texts(
            Res.string.torrent_error_disk_full_title,
            Res.string.torrent_error_disk_full_description,
            Res.string.torrent_error_disk_full_suggestion,
        )

        TorrentFailure.DISK_ERROR -> Texts(
            Res.string.torrent_error_disk_error_title,
            Res.string.torrent_error_disk_error_description,
            Res.string.torrent_error_disk_error_suggestion,
        )

        TorrentFailure.ENGINE_UNAVAILABLE -> Texts(
            Res.string.torrent_error_engine_unavailable_title,
            Res.string.torrent_error_engine_unavailable_description,
            Res.string.torrent_error_engine_unavailable_suggestion,
        )

        TorrentFailure.PROXY_UNKNOWN -> Texts(
            Res.string.torrent_error_proxy_unknown_title,
            Res.string.torrent_error_proxy_unknown_description,
            Res.string.torrent_error_proxy_unknown_suggestion,
        )

        TorrentFailure.UNKNOWN -> Texts(
            Res.string.torrent_error_unknown_title,
            Res.string.torrent_error_unknown_description,
            Res.string.torrent_error_unknown_suggestion,
        )
    }
}
