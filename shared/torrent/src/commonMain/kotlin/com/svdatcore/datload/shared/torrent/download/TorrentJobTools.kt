package com.svdatcore.datload.shared.torrent.download

import com.svdatcore.core.downloader.exception.NoSpaceInStorageException
import com.svdatcore.core.downloader.utils.FileNameUtil
import com.svdatcore.datload.shared.torrent.engine.TorrentEngine
import com.svdatcore.datload.shared.torrent.metadata.TorrentSource
import java.io.File
import kotlin.time.Duration
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * What the jobs share.
 */
class TorrentJobTools(
    val engine: TorrentEngine,
    val source: TorrentSource,
    val retryDelay: Duration,
    val requirements: TorrentRequirements = TorrentRequirements(),
) {
    val naming = TorrentNaming()
}

/**
 * @param freeSpace of the disk that has this folder, null when it is not known
 */
class TorrentRequirements(private val freeSpace: (File) -> Long? = ::freeSpaceOf) {
    /**
     * @throws NoSpaceInStorageException better now than in three hours
     */
    fun check(item: TorrentDownloadItem, missingBytes: Long) {
        val available = freeSpace(File(item.folder)) ?: return
        if (missingBytes > available) throw NoSpaceInStorageException(available, missingBytes)
    }
}

private fun freeSpaceOf(folder: File): Long? {
    return generateSequence(folder.absoluteFile) { it.parentFile }
        .firstOrNull { it.exists() }
        ?.usableSpace
        ?.takeIf { it > 0 }
}

/**
 * Two torrents that start together must not choose the same name.
 */
class TorrentNaming {
    private val lock = Mutex()

    /**
     * @param take called with a name that no file and no other download has
     */
    suspend fun claim(job: TorrentDownloadJob, wantedName: String, take: (String) -> Unit) = lock.withLock {
        val manager = job.downloadManager
        val others = manager.dlListDb.getAll().filter { it.id != job.id }.map(manager::calculateOutputFile).toSet()
        val file = FileNameUtil.numberedIfExists(File(job.downloadItem.folder, wantedName)).first { it !in others }
        take(file.name)
        job.saveState().getOrThrow()
    }
}
