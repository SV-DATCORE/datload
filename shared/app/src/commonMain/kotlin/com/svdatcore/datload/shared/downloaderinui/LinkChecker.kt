package com.svdatcore.datload.shared.downloaderinui

import com.svdatcore.core.downloader.connection.IResponseInfo
import com.svdatcore.core.downloader.downloaditem.IDownloadCredentials
import com.svdatcore.core.util.HttpUrlUtils
import com.svdatcore.core.util.flow.mapStateFlow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

abstract class LinkChecker<
        Credentials : IDownloadCredentials,
        ResponseInfo : IResponseInfo,
        TDownloadSize : DownloadSize,
        >(
    initialCredentials: Credentials
) {
    //input
    val credentials = MutableStateFlow(initialCredentials)

    abstract val suggestedName: StateFlow<String?>
    abstract val downloadSize: StateFlow<TDownloadSize?>

    private val _isLoading = MutableStateFlow(false)
    val isLoading = _isLoading.asStateFlow()
    private val _responseResult = MutableStateFlow<Result<ResponseInfo>?>(null)
    val responseResult = _responseResult.asStateFlow()
    val responseInfo = _responseResult.mapStateFlow {
        it?.getOrNull()
    }

    private val _isValid = MutableStateFlow(false)
    private val isValid = _isValid.asStateFlow()

    abstract fun infoUpdated(responseInfo: ResponseInfo?)
    abstract suspend fun actualCheck(credentials: Credentials): ResponseInfo

    /**
     * nothing is sent for a link that is still being typed
     */
    protected open fun canCheck(link: String): Boolean = HttpUrlUtils.isValidUrl(link)

    fun isValidCredentials(credentials: Credentials): Boolean {
        return runCatching {
            credentials.validateCredentials()
            true
        }.getOrElse { false }
    }

    private fun setResult(responseResult: Result<ResponseInfo>?) {
        _responseResult.update { responseResult }
        // update only on success
        infoUpdated(responseResult?.getOrNull())
        validate()
    }

    private fun validate() {
        val isValid = isValidCredentials(this.credentials.value)
        _isValid.update { isValid }
    }

    @Volatile
    private var checkedCredentials: Credentials? = null

    /** false when the server was already asked about the same link, with the same headers and password */
    fun needsCheck(): Boolean = credentials.value != checkedCredentials

    suspend fun check() {
        val downloadCredentials = credentials.value
        checkedCredentials = downloadCredentials
        val link = downloadCredentials.link
        val canCheck = link.isNotBlank() && canCheck(link)
        setResult(null)
        _isLoading.update { canCheck }
        if (!canCheck) {
            return
        }
        val result = runCatching {
            actualCheck(downloadCredentials)
        }
        // a cancelled check is followed by another one: being replaced is not a failure to show
        currentCoroutineContext().ensureActive()
        _isLoading.update { false }
        setResult(result)
    }
}
