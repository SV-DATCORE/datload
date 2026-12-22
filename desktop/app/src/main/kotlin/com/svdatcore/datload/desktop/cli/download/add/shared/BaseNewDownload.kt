package com.svdatcore.datload.desktop.cli.download.add.shared

import com.svdatcore.datload.desktop.utils.singleInstance.SingleInstanceManager
import com.svdatcore.datload.integration.model.IDownloadCredentialsFromIntegration
import com.svdatcore.datload.integration.model.NewDownloadTask
import com.github.ajalt.clikt.command.SuspendingCliktCommand
import com.github.ajalt.clikt.core.ParameterHolder
import com.github.ajalt.clikt.core.PrintCompletionMessage
import com.github.ajalt.clikt.parameters.options.*
import com.github.ajalt.clikt.parameters.types.file
import com.github.ajalt.clikt.parameters.types.long
import com.svdatcore.core.util.FileNameValidator
import com.svdatcore.core.util.DownloadLinkUtils
import com.svdatcore.core.util.HttpUrlUtils

abstract class BaseNewDownload(
    name: String
) : SuspendingCliktCommand(name) {
    val outputDir by option("--folder")
        .file(canBeFile = false)
    val name by option("--name")
        .validate { require(FileNameValidator.isValidFileName(it)) { "this is not a valid file name" } }
    val downloadPage by option("--download-page")
        .validate { require(HttpUrlUtils.isValidUrl(it)) { "this is not the address of a web page" } }

    val start by option(
        "--start",
        help = "also start the download"
    ).flag()
    val startQueue by option(
        "--start-queue",
        help = "also start the download queue"
    ).flag()
    val category by option(
        "--category",
    ).long()
    val queue by option(
        "--queue",
    ).long()

    override suspend fun run() {
        val id = SingleInstanceManager.get().awokenAppIPCService().getService().useService {
            it.addDownload(createTask())
        }
        throw PrintCompletionMessage(id.toString())
    }

    protected fun createTask() = NewDownloadTask(
        downloadSource = createDownload(),
        // the app runs in another folder than this command, a relative path would lead it elsewhere
        folder = outputDir?.absoluteFile?.normalize()?.path,
        name = name,
        queueId = queue,
        categoryId = category,
        startDownload = start,
        startQueue = startQueue
    )

    abstract fun createDownload(): IDownloadCredentialsFromIntegration


    // utilities
    fun ParameterHolder.headersOption() = option("--header", "-h")
        .convert {
            // only the first one separates the name from the value: cookies and addresses contain them too
            val separator = it.indexOfFirst { char -> char == '=' || char == ':' }
            val key = it.take(separator.coerceAtLeast(0)).trim()
            if (key.isEmpty()) fail("a header needs a name and a value, like \"Referer: https://site.example/\"")
            key to it.drop(separator + 1).trim()
        }
        .multiple()

    fun ParameterHolder.linkOption() = option("--link")
        .required()
        .validate { require(DownloadLinkUtils.isValidLink(it)) { "this is not the link of a file" } }
}
