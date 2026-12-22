package com.svdatcore.datload.shared.util.siteexplorer

import com.svdatcore.core.downloader.connection.HttpDownloaderClient
import com.svdatcore.core.util.DownloadLinkUtils
import com.svdatcore.core.util.torrent.TorrentLink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Follows the links of a site from page to page, and gathers the files that it offers. */
class SiteExplorer(
    client: HttpDownloaderClient,
    private val maxPages: Int = MAX_PAGES,
    private val maxFiles: Int = MAX_FILES,
) {
    private val reader = SitePageReader(client)

    /** It stops when the flow is no longer collected. Only the last state matters. */
    fun explore(request: SiteExplorationRequest): Flow<SiteExploration> = channelFlow {
        val run = Run(request)
        val updates = launch { run.state.collect { send(it) } }
        run.explore()
        updates.cancel()
        send(run.state.value.copy(isFinished = true))
    }.conflate()

    private inner class Run(private val request: SiteExplorationRequest) {
        val state = MutableStateFlow(SiteExploration())

        @Volatile
        private var site = request.address
        private val start = request.address.start.toString()
        private val connections = Semaphore(MAX_CONNECTIONS)
        private val knownPages = MutableStateFlow(emptySet<String>())
        private val knownFiles = MutableStateFlow(emptySet<String>())

        suspend fun explore() {
            var pages = newPages(listOf(start))
            for (level in 0..request.depth) {
                if (pages.isEmpty()) return
                val next = MutableStateFlow(emptyList<String>())
                coroutineScope {
                    pages.forEach { page ->
                        launch {
                            val links = connections.withPermit { visit(page) }
                            next.update { it + links }
                        }
                    }
                }
                pages = if (level < request.depth) newPages(next.value) else emptyList()
            }
        }

        /** @return the pages it leads to */
        private suspend fun visit(page: String): List<String> {
            val content = try {
                reader.read(page)
            } catch (e: Exception) {
                // a slow page is only one page less, the end of the exploration is something else
                if (e is CancellationException && e !is TimeoutCancellationException) throw e
                onFailure(page, e)
                return emptyList()
            }
            val pages = when (content) {
                is SiteContent.File -> {
                    addFiles(listOf(SiteFile(content.address, content.name ?: nameOf(content.address), page, content.size)))
                    emptyList()
                }

                is SiteContent.Page -> linksOf(page, content)
            }
            state.update { it.copy(visitedPages = it.visitedPages + 1) }
            return pages
        }

        private fun linksOf(page: String, content: SiteContent.Page): List<String> {
            if (page == start) site = site.redirectedTo(content.address)
            // the page may have sent us to another site
            if (site.pageOf(content.address) == null) return emptyList()
            val (files, pages) = content.links.partition { it.isFile }
            addFiles(
                files.map { it.address.substringBefore('#') }
                    .filter(::canDownload)
                    .map { SiteFile(link = it, name = nameOf(it), page = content.address) }
            )
            return pages.map { it.address }
        }

        private fun onFailure(page: String, failure: Exception) {
            state.update {
                it.copy(
                    visitedPages = it.visitedPages + 1,
                    failedPages = it.failedPages + 1,
                    startFailure = if (page == start) failure else it.startFailure,
                )
            }
        }

        /** Called between two levels, never by two pages at once. */
        private fun newPages(links: List<String>): List<String> {
            val found = links.mapNotNull { site.pageOf(it)?.toString() }.distinct() - knownPages.value
            val accepted = found.take(maxPages - knownPages.value.size)
            knownPages.update { it + accepted }
            state.update {
                it.copy(
                    knownPages = knownPages.value.size,
                    isLimitReached = it.isLimitReached || accepted.size < found.size,
                )
            }
            return accepted
        }

        private fun addFiles(files: List<SiteFile>) {
            val before = knownFiles.getAndUpdate { known -> known + files.map { it.link } }
            val newFiles = files.filter { it.link !in before }.distinctBy { it.link }
            state.update {
                val all = it.files + newFiles
                it.copy(files = all.take(maxFiles), isLimitReached = it.isLimitReached || all.size > maxFiles)
            }
        }
    }

    private fun canDownload(link: String): Boolean {
        return DownloadLinkUtils.isValidLink(link) || TorrentLink.parse(link) is TorrentLink.Magnet
    }

    private fun nameOf(link: String): String {
        val torrent = TorrentLink.parse(link)
        if (torrent is TorrentLink.Magnet) return torrent.displayName ?: torrent.infoHash
        return DownloadLinkUtils.extractNameFromLink(link) ?: link
    }

    private companion object {
        // a site must not suffer from the exploration
        const val MAX_CONNECTIONS = 4
        const val MAX_PAGES = 500
        const val MAX_FILES = 10_000
    }
}
