package com.svdatcore.datload.desktop.youtube.ui

import com.svdatcore.core.resources.contracts.MyStringResource
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.compose.asStringSourceWithARgs
import com.svdatcore.datload.desktop.youtube.YouTubeException
import com.svdatcore.datload.desktop.youtube.YouTubeFailure
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorMapper
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorMapper.Companion.createErrorReason
import com.svdatcore.datload.shared.util.downloaderror.DownloadErrorReason

object YouTubeDownloadErrorMapper : DownloadErrorMapper {
    private class Texts(val title: MyStringResource, val description: MyStringResource, val suggestion: MyStringResource)

    override fun accept(throwable: Throwable): Boolean = throwable is YouTubeException

    override fun getReason(throwable: Throwable): DownloadErrorReason {
        val texts = textsOf((throwable as YouTubeException).failure)
        // only the description of an unknown failure has a place for it
        val detail = Res.string.youtube_error_unknown_description_createArgs(detail = throwable.message.orEmpty())
        return createErrorReason(
            title = texts.title.asStringSource().getString(),
            description = texts.description.asStringSourceWithARgs(detail).getString(),
            suggestion = texts.suggestion.asStringSource().getString(),
            throwable = throwable,
        )
    }

    private fun textsOf(failure: YouTubeFailure): Texts = when (failure) {
        YouTubeFailure.INVALID_LINK -> Texts(
            Res.string.youtube_error_invalid_link_title,
            Res.string.youtube_error_invalid_link_description,
            Res.string.youtube_error_invalid_link_suggestion,
        )

        YouTubeFailure.UNAVAILABLE -> Texts(
            Res.string.youtube_error_unavailable_title,
            Res.string.youtube_error_unavailable_description,
            Res.string.youtube_error_unavailable_suggestion,
        )

        YouTubeFailure.PRIVATE -> Texts(
            Res.string.youtube_error_private_title,
            Res.string.youtube_error_private_description,
            Res.string.youtube_error_private_suggestion,
        )

        YouTubeFailure.AGE_RESTRICTED -> Texts(
            Res.string.youtube_error_age_restricted_title,
            Res.string.youtube_error_age_restricted_description,
            Res.string.youtube_error_age_restricted_suggestion,
        )

        YouTubeFailure.BOT_CHECK -> Texts(
            Res.string.youtube_error_bot_check_title,
            Res.string.youtube_error_bot_check_description,
            Res.string.youtube_error_bot_check_suggestion,
        )

        YouTubeFailure.GEO_BLOCKED -> Texts(
            Res.string.youtube_error_geo_blocked_title,
            Res.string.youtube_error_geo_blocked_description,
            Res.string.youtube_error_geo_blocked_suggestion,
        )

        YouTubeFailure.FORMAT_UNAVAILABLE -> Texts(
            Res.string.youtube_error_format_unavailable_title,
            Res.string.youtube_error_format_unavailable_description,
            Res.string.youtube_error_format_unavailable_suggestion,
        )

        YouTubeFailure.LIVE -> Texts(
            Res.string.youtube_error_live_title,
            Res.string.youtube_error_live_description,
            Res.string.youtube_error_live_suggestion,
        )

        YouTubeFailure.PROTECTED -> Texts(
            Res.string.youtube_error_protected_title,
            Res.string.youtube_error_protected_description,
            Res.string.youtube_error_protected_suggestion,
        )

        YouTubeFailure.DISK_FULL -> Texts(
            Res.string.youtube_error_disk_full_title,
            Res.string.youtube_error_disk_full_description,
            Res.string.youtube_error_disk_full_suggestion,
        )

        YouTubeFailure.NETWORK -> Texts(
            Res.string.youtube_error_network_title,
            Res.string.youtube_error_network_description,
            Res.string.youtube_error_network_suggestion,
        )

        YouTubeFailure.CONVERSION -> Texts(
            Res.string.youtube_error_conversion_title,
            Res.string.youtube_error_conversion_description,
            Res.string.youtube_error_conversion_suggestion,
        )

        YouTubeFailure.MISSING_COMPONENTS -> Texts(
            Res.string.youtube_error_missing_components_title,
            Res.string.youtube_error_missing_components_description,
            Res.string.youtube_error_missing_components_suggestion,
        )

        YouTubeFailure.COMPONENT_BLOCKED -> Texts(
            Res.string.youtube_error_component_blocked_title,
            Res.string.youtube_error_component_blocked_description,
            Res.string.youtube_error_component_blocked_suggestion,
        )

        YouTubeFailure.UNKNOWN -> Texts(
            Res.string.youtube_error_unknown_title,
            Res.string.youtube_error_unknown_description,
            Res.string.youtube_error_unknown_suggestion,
        )
    }
}
