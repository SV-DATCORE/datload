package com.svdatcore.datload.shared.torrent.ui

import com.svdatcore.core.util.flow.combineStateFlows
import com.svdatcore.core.util.flow.mapStateFlow
import com.svdatcore.datload.shared.torrent.metadata.TorrentFile
import com.svdatcore.datload.shared.torrent.metadata.TorrentMetadata
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Lets the user choose between the files of a torrent.
 *
 * @param selection indexes of the wanted files, null for all of them
 */
class TorrentFileSelection(
    metadata: StateFlow<TorrentMetadata?>,
    private val selection: MutableStateFlow<List<Int>?>,
) {
    /**
     * empty when there is nothing to choose
     */
    val files: StateFlow<List<TorrentFile>> = metadata.mapStateFlow { known ->
        known?.files.orEmpty().takeIf { it.size > 1 }.orEmpty()
    }

    val selected: StateFlow<Set<Int>> = combineStateFlows(files, selection) { files, selection ->
        selection?.toSet() ?: files.map { it.index }.toSet()
    }

    fun select(file: TorrentFile, isWanted: Boolean) {
        save(if (isWanted) selected.value + file.index else selected.value - file.index)
    }

    fun selectAll(areWanted: Boolean) {
        save(if (areWanted) files.value.map { it.index }.toSet() else emptySet())
    }

    private fun save(wanted: Set<Int>) {
        selection.value = if (wanted.size == files.value.size) null else wanted.sorted()
    }
}
