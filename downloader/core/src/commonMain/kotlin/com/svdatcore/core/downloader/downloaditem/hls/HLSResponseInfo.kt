package com.svdatcore.core.downloader.downloaditem.hls

import io.lindstrom.m3u8.model.KeyMethod
import io.lindstrom.m3u8.model.MediaPlaylist
import io.lindstrom.m3u8.parser.MediaPlaylistParser
import io.lindstrom.m3u8.parser.ParsingMode
import com.svdatcore.core.downloader.connection.Connection
import com.svdatcore.core.downloader.connection.IResponseInfo
import com.svdatcore.core.downloader.connection.response.HttpResponseInfo
import com.svdatcore.core.downloader.connection.response.expectSuccess
import com.svdatcore.core.util.HttpUrlUtils
import okio.buffer
import java.io.IOException

data class HLSResponseInfo(
    val httpResponseInfo: HttpResponseInfo,
    val hlsManifest: MediaPlaylist
) : IResponseInfo {
    val name: String?
        get() = httpResponseInfo.fileName

    /** the address of the playlist after the redirections */
    val playlistUrl: String
        get() = httpResponseInfo.requestUrl
    val duration = hlsManifest.mediaSegments()
        .sumOf { it.duration() }
        .takeIf { it > 0 }

    override val isSuccessFul: Boolean
        get() = httpResponseInfo.isSuccessFul
    override val requiresAuth: Boolean
        get() = httpResponseInfo.requireBasicAuth
    override val requireBasicAuth: Boolean
        get() = httpResponseInfo.requireBasicAuth
    override val isWebPage: Boolean
        get() = httpResponseInfo.isWebPage
    override val resumeSupport: Boolean
        get() = true
    override val unsuccessFullException: Throwable?
        get() = httpResponseInfo.unsuccessFullException

    companion object {
        fun fromConnection(connection: Connection<HttpResponseInfo>): HLSResponseInfo {
            expectSuccess(connection)
            val data = connection.source.buffer().use {
                if (it.request(MAXIMUM_PLAYLIST_SIZE + 1)) {
                    throw BadHLSResponseException("the content is too big for hls playlist")
                }
                it.readUtf8()
            }
            val playlist = try {
                parseHLSAsMediaPlaylist(data)
            } catch (e: Exception) {
                throw BadHLSResponseException("can't parse HLS playlist", e)
            }
            val mediaSegments = playlist.mediaSegments()
            if (mediaSegments.isEmpty()) {
                throw UnsupportedOperationException(
                    "playlist has no segments"
                )
            }
            if (isMediaPlayListEncrypted(playlist)) {
                throw UnsupportedOperationException(
                    "Encrypted HLS playlists are not supported"
                )
            }
            expectJoinableSegments(playlist, connection.responseInfo.requestUrl)
            return HLSResponseInfo(
                connection.responseInfo,
                playlist,
            )
        }

        /**
         * The segments are put one after the other in a file, which only works with .ts and fMP4.
         *
         * Many servers give their segments an address without extension: they are taken for .ts, and the first one is
         * checked when it is received, see [expectTransportStream].
         */
        private fun expectJoinableSegments(playlist: MediaPlaylist, playlistUrl: String) {
            val initializations = playlist.initializationSegments()
            val firstSegment = playlist.mediaSegments().first()
            if (initializations.isNotEmpty()) {
                if (initializations.size > 1 || firstSegment.segmentMap().isEmpty) {
                    throw UnsupportedOperationException(
                        "HLS streams that change their initialization segment are not supported"
                    )
                }
                return
            }
            val link = HttpUrlUtils
                .createURL(playlistUrl)
                .resolve(firstSegment.uri())
            val extension = link?.let(::segmentExtensionOf)
            if (link == null || extension in OTHER_SEGMENT_EXTENSIONS) {
                throw UnsupportedOperationException(
                    "Only HLS .ts and fMP4 segments are supported, but '$extension' provided"
                )
            }
        }

        private fun parseHLSAsMediaPlaylist(data: String): MediaPlaylist {
            val playlistParser = MediaPlaylistParser(ParsingMode.LENIENT)
            return playlistParser.readPlaylist(data)
        }

        /** audio, subtitles, fMP4 without its initialization segment... they can't be joined in a .ts file */
        private val OTHER_SEGMENT_EXTENSIONS = setOf(
            "mp4", "m4s", "m4v", "m4a", "m4f", "cmfv", "cmfa", "cmft", "fmp4", "webm", "mkv", "mts", "m2ts",
            "aac", "ac3", "ec3", "mp3", "ogg", "opus", "wav", "flac", "vtt", "webvtt", "srt", "ttml", "m3u8", "mpd",
        )

        /** as in the extension: application/vnd.apple.mpegurl, application/x-mpegurl, audio/mpegurl, audio/x-mpegurl */
        private const val HLS_CONTENT_TYPE = "mpegurl"

        /** a long video whose links are signed has a playlist of several MB, but nothing says that the server is honest */
        private const val MAXIMUM_PLAYLIST_SIZE = 32 * 1024 * 1024L

        /**
         * if no hls content-size received we check this
         */
        private const val MAXIMUM_ALLOWED_SIZE = 2 * 1024 * 1024 // 2MiB
        private fun expectSuccess(connection: Connection<HttpResponseInfo>) {
            connection.responseInfo.expectSuccess()
            val contentType = connection.responseInfo.responseHeaders["content-type"]
            var error: String? = null
            if (contentType == null) {
                error = "no content type is provided"
            } else {
                val isHLSContentType = contentType.contains(HLS_CONTENT_TYPE, ignoreCase = true)
                if (!isHLSContentType) {
                    error = "content type is not hls compatible: $contentType"
                }
            }
            if (error != null) {
                val contentLength = connection.responseInfo.contentLength
                if (contentLength == null) {
                    error += ", and content length is unknown"
                } else {
                    if (contentLength > MAXIMUM_ALLOWED_SIZE) {
                        error += ", and returned content length is too big for hls playlist"
                    } else {
                        error = null
                    }
                }
            }
            if (error != null) {
                throw BadHLSResponseException(error)
            }
        }

        private fun isMediaPlayListEncrypted(playlist: MediaPlaylist): Boolean {
            return playlist.mediaSegments().any {
                it.segmentKeys().any { key ->
                    key.method() != KeyMethod.NONE
                }
            }
        }
    }
}

class BadHLSResponseException(
    message: String, cause: Throwable? = null
) : IOException(message, cause)
