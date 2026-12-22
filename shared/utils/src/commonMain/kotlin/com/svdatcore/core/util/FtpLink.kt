package com.svdatcore.core.util

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * The address of a file on an FTP server.
 *
 * @param path from the folder where the server places the user, as RFC 1738 asks: `ftp://host/%2Fetc/motd` starts at
 * the root
 */
class FtpLink private constructor(
    val host: String,
    val port: Int,
    val username: String?,
    val password: String?,
    val path: String,
) {
    val fileName: String get() = path.substringAfterLast('/')

    /** The same address, without the name and the password that it may contain. */
    val publicAddress: String
        get() {
            // without this, a path which starts at the root would become one of the folder of the user
            val root = if (path.startsWith('/')) "%2F" else ""
            return "$serverAddress$root${encodePath(path.removePrefix("/"))}"
        }

    /** The address of the server alone. */
    val serverAddress: String
        get() {
            val hostInLink = if (':' in host) "[$host]" else host
            val portInLink = if (port == DEFAULT_PORT) "" else ":$port"
            return "$PREFIX$hostInLink$portInLink/"
        }

    /** Nobody has to find the address of a server which is already an address. */
    val isIpAddress: Boolean get() = ':' in host || host.matches(ipv4)

    companion object {
        private const val PREFIX = "ftp://"
        private const val DEFAULT_PORT = 21
        private val ipv4 = Regex("""\d{1,3}(\.\d{1,3}){3}""")
        private val explicitPort = Regex(""":\d+$""")
        private val transferType = Regex(""";type=[aid]$""", RegexOption.IGNORE_CASE)

        fun isFtp(link: String): Boolean = link.trimStart().startsWith(PREFIX, ignoreCase = true)

        /** @return null when it is not the link of a file */
        fun parse(link: String): FtpLink? {
            if (!isFtp(link)) return null
            val address = link.trim().drop(PREFIX.length)
            // the rest follows the rules of http links, except that a name can contain a question mark
            val url = "http://${address.replace("?", "%3F")}".toHttpUrlOrNull() ?: return null
            val path = url.pathSegments.joinToString("/").replace(transferType, "")
            val texts = listOf(url.username, url.password, path)
            return when {
                // it is a folder
                path.isEmpty() || path.endsWith('/') -> null
                // a line break would add a command to the one that is sent
                texts.any { text -> text.any(Char::isISOControl) } -> null
                else -> FtpLink(
                    host = url.host,
                    port = if (hasPort(address)) url.port else DEFAULT_PORT,
                    username = url.username.ifEmpty { null },
                    password = url.password.ifEmpty { null },
                    path = path,
                )
            }
        }

        private fun encodePath(path: String): String = HttpUrl.Builder()
            .scheme("http")
            .host("localhost")
            .apply { path.split('/').forEach(::addPathSegment) }
            .build()
            .encodedPath
            .removePrefix("/")

        private fun hasPort(address: String): Boolean = address
            .takeWhile { it != '/' && it != '\\' && it != '#' }
            .substringAfterLast('@')
            .contains(explicitPort)
    }
}
