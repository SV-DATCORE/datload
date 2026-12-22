package com.svdatcore.datload.shared.pages.zippreview

import com.arkivanov.decompose.ComponentContext
import com.svdatcore.core.downloader.downloaditem.http.IHttpBasedDownloadCredentials
import com.svdatcore.core.util.logger.appLogger
import com.svdatcore.datload.shared.util.BaseComponent
import com.svdatcore.datload.shared.util.zip.RemoteZip
import com.svdatcore.datload.shared.util.zip.ZipItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ZipPreviewRequest(val name: String, val credentials: IHttpBasedDownloadCredentials)

class ZipPreviewComponent(
    ctx: ComponentContext,
    private val zip: RemoteZip,
    val request: ZipPreviewRequest,
    val onClose: () -> Unit,
) : BaseComponent(ctx) {
    sealed interface State {
        data object Loading : State
        data class Failed(val failure: Exception) : State
        data class Loaded(val items: List<ZipItem>) : State {
            val files: List<ZipItem> = items.filterNot { it.isFolder }.sortedBy { it.path.lowercase() }
            val size: Long = files.sumOf { it.size }
        }
    }

    private val _state = MutableStateFlow<State>(State.Loading)
    val state = _state.asStateFlow()

    private val _searched = MutableStateFlow("")
    val searched = _searched.asStateFlow()

    private var job: Job? = null

    init {
        load()
    }

    fun setSearched(text: String) = _searched.update { text }

    fun load() {
        job?.cancel()
        _state.value = State.Loading
        job = scope.launch {
            _state.value = try {
                // a server can send a list of hundreds of thousands of files
                withContext(Dispatchers.Default) { State.Loaded(zip.list(request.credentials)) }
            } catch (e: TimeoutCancellationException) {
                State.Failed(e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                appLogger.w("the content of a ZIP file can't be listed", e)
                State.Failed(e)
            }
        }
    }
}
