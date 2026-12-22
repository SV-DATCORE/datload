package com.svdatcore.datload.shared.pages.siteexplorer

import com.arkivanov.decompose.ComponentContext
import com.svdatcore.core.util.HttpUrlUtils
import com.svdatcore.datload.shared.util.BaseComponent
import com.svdatcore.datload.shared.util.ClipboardUtil
import com.svdatcore.datload.shared.util.category.Category
import com.svdatcore.datload.shared.util.mvi.ContainsEffects
import com.svdatcore.datload.shared.util.mvi.supportEffects
import com.svdatcore.datload.shared.util.siteexplorer.SiteAddress
import com.svdatcore.datload.shared.util.siteexplorer.SiteExploration
import com.svdatcore.datload.shared.util.siteexplorer.SiteExplorationRequest
import com.svdatcore.datload.shared.util.siteexplorer.SiteExplorer
import com.svdatcore.datload.shared.util.siteexplorer.SiteFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SiteExplorerComponent(
    ctx: ComponentContext,
    private val explorer: SiteExplorer,
    private val getCategories: () -> List<Category>,
    private val onDownloadRequested: (List<SiteFile>) -> Unit,
    val onClose: () -> Unit,
) : BaseComponent(ctx), ContainsEffects<SiteExplorerComponent.Effects> by supportEffects() {
    private val _options = MutableStateFlow(Options())
    val options = _options.asStateFlow()

    /** null before the first exploration */
    private val _exploration = MutableStateFlow<SiteExploration?>(null)
    val exploration = _exploration.asStateFlow()

    private val _selection = MutableStateFlow(SiteFileSelection())
    val selection = _selection.asStateFlow()

    private var job: Job? = null

    init {
        scope.launch {
            val copied = withContext(Dispatchers.Default) { ClipboardUtil.read()?.trim() } ?: return@launch
            if (HttpUrlUtils.isValidUrl(copied)) _options.update { if (it.address.isEmpty()) it.copy(address = copied) else it }
        }
    }

    fun setAddress(address: String) = _options.update { it.copy(address = address) }
    fun setDepth(depth: Int) = _options.update { it.copy(depth = depth.coerceIn(0, MAX_DEPTH)) }
    fun setFolderOnly(isFolderOnly: Boolean) = _options.update { it.copy(isFolderOnly = isFolderOnly) }
    fun setFilter(filter: SiteFileSelection.Filter) = _selection.update { it.copy(filter = filter) }
    fun setSearched(text: String) = _selection.update { it.copy(searched = text) }
    fun choose(file: SiteFile, isChosen: Boolean) = _selection.update { it.choose(file.link, isChosen) }
    fun chooseVisible(isChosen: Boolean) = _selection.update { it.chooseVisible(isChosen) }

    fun explore() {
        val request = _options.value.toRequest() ?: return
        job?.cancel()
        _exploration.value = SiteExploration()
        _selection.value = SiteFileSelection(categories = getCategories())
        job = scope.launch {
            explorer.explore(request).flowOn(Dispatchers.Default).collect { state ->
                _exploration.value = state
                _selection.update { it.copy(files = state.files) }
            }
        }
    }

    /** what was already found stays */
    fun stop() {
        job?.cancel()
        _exploration.update { it?.copy(isFinished = true) }
    }

    fun download() {
        val files = _selection.value.toDownload
        if (files.isEmpty()) return
        stop()
        onDownloadRequested(files)
        onClose()
    }

    fun bringToFront() {
        sendEffect(Effects.BringToFront)
    }

    data class Options(
        val address: String = "",
        val depth: Int = 1,
        val isFolderOnly: Boolean = false,
    ) {
        fun toRequest(): SiteExplorationRequest? {
            return SiteAddress.parse(address, isFolderOnly)?.let { SiteExplorationRequest(it, depth) }
        }
    }

    sealed interface Effects {
        data object BringToFront : Effects
    }

    companion object {
        const val MAX_DEPTH = 5
    }
}
