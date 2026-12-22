package com.svdatcore.core.downloader.connection.ftp

import com.svdatcore.core.util.FtpLink
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPConnectionClosedException
import org.apache.commons.net.ftp.FTPReply
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.time.DateTimeException
import java.time.Duration
import java.time.Instant

internal data class FtpAccount(val username: String, val password: String) {
    /** never in a log */
    override fun toString(): String = "FtpAccount"

    companion object {
        // what the servers open to everyone expect, it must not tell who is downloading
        val Anonymous = FtpAccount("anonymous", "anonymous@example.com")
    }
}

internal data class FtpFileInfo(val size: Long?, val lastModified: Instant?)

/**
 * One connection to a server, for one file. Only [abort] can be called from another thread.
 *
 * Every function can throw [FTPConnectionClosedException], see [toRefusal].
 */
internal class FtpSession(private val link: FtpLink, route: FtpRoute) {
    private val sockets = FtpSocketFactory(route, link.host)
    private val client = FTPClient().apply {
        setSocketFactory(sockets)
        connectTimeout = CONNECT_TIMEOUT.toMillis().toInt()
        defaultTimeout = READ_TIMEOUT.toMillis().toInt()
        setDataTimeout(READ_TIMEOUT)
        controlEncoding = Charsets.UTF_8.name()
        // PASV contains an address which is often wrong behind a router, EPSV only contains a port
        isUseEPSVwithIPv4 = true
    }

    /** Closes everything at once. */
    fun abort() = sockets.closeAll()

    /** @throws FtpRefusal */
    fun open(address: InetAddress, account: FtpAccount) {
        client.connect(address, link.port)
        client.soTimeout = READ_TIMEOUT.toMillis().toInt()
        expect(FTPReply.isPositiveCompletion(client.replyCode))
        expect(client.login(account.username, account.password))
        if (link.path.any { it.code > LAST_ASCII_CHARACTER }) {
            // some servers only understand these names after this, the others refuse it without any consequence
            client.sendCommand("OPTS", "UTF8 ON")
        }
        expect(client.setFileType(FTP.BINARY_FILE_TYPE))
        client.enterLocalPassiveMode()
    }

    /** @throws FtpRefusal when there is no such file */
    fun readInfo(): FtpFileInfo {
        val size = client.getSize(link.path)?.trim()?.toLongOrNull()?.takeIf { it >= 0 }
        if (size == null && client.replyCode in MISSING_FILE) throw refusal()
        return FtpFileInfo(size, readLastModified())
    }

    private fun readLastModified(): Instant? = try {
        client.mdtmInstant(link.path)
    } catch (_: DateTimeException) {
        // a server is free to answer anything, the date is only a detail
        null
    }

    fun canRestart(): Boolean {
        // zero is accepted by servers which refuse all the others
        val isAccepted = client.rest("1") == FTPReply.FILE_ACTION_PENDING
        if (isAccepted) client.rest("0")
        return isAccepted
    }

    /** @throws FtpRefusal */
    fun receive(offset: Long): InputStream {
        client.restartOffset = offset
        return client.retrieveFileStream(link.path) ?: throw refusal()
    }

    /** The end of the data does not say whether the server has sent everything or has given up. */
    fun expectCompleteTransfer() {
        if (!client.completePendingCommand()) {
            throw IOException("the FTP server stopped the transfer: ${client.replyCode}")
        }
    }

    /** The library does not see an answer in this one, but it is what a server says when it has too many connections. */
    fun toRefusal(e: FTPConnectionClosedException): FtpRefusal =
        FtpRefusal(FTPReply.SERVICE_NOT_AVAILABLE, "the server closed the connection").apply { initCause(e) }

    private fun expect(isAccepted: Boolean) {
        if (!isAccepted) throw refusal()
    }

    private fun refusal() = FtpRefusal(
        replyCode = client.replyCode,
        replyText = client.replyString.orEmpty().trim().drop(REPLY_CODE_LENGTH).trim().take(MAX_REPLY_LENGTH),
    )

    private companion object {
        val CONNECT_TIMEOUT: Duration = Duration.ofSeconds(15)
        val READ_TIMEOUT: Duration = Duration.ofSeconds(30)
        val MISSING_FILE = setOf(FTPReply.FILE_UNAVAILABLE, FTPReply.FILE_NAME_NOT_ALLOWED)
        const val LAST_ASCII_CHARACTER = 127
        const val REPLY_CODE_LENGTH = 3
        const val MAX_REPLY_LENGTH = 200
    }
}
