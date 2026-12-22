package com.svdatcore.datload.shared.downloaderinui.add

import com.svdatcore.datload.shared.downloaderinui.DownloadSize
import com.svdatcore.datload.shared.downloaderinui.LinkChecker
import com.svdatcore.datload.shared.util.DownloadSystem
import com.svdatcore.core.downloader.connection.IResponseInfo
import com.svdatcore.core.downloader.downloaditem.IDownloadCredentials
import com.svdatcore.core.downloader.utils.DuplicateFilterByPath
import com.svdatcore.core.util.FileNameValidator
import com.svdatcore.core.util.osfileutil.FileUtils
import com.svdatcore.core.util.flow.mapStateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.io.File

class NewDownloadChecker<
        Credentials : IDownloadCredentials,
        ResponseInfo : IResponseInfo,
        TDownloadSize : DownloadSize,
        >(
    initialName: String,
    initialFolder: String,
    private val linkChecker: LinkChecker<Credentials, ResponseInfo, TDownloadSize>,
    private val downloadSystem: DownloadSystem,
) {

    val canAddResult = MutableStateFlow(null as CanAddResult?)
    val canAdd = canAddResult.mapStateFlow() {
        it is CanAddResult.CanAdd
    }
    val isDuplicate = canAddResult.mapStateFlow() {
        it is CanAddResult.DownloadAlreadyExists
    }

    @Volatile
    var name: String = initialName
        private set

    @Volatile
    var folder: String = initialFolder
        private set

    // The answer was about another file. It is forgotten here, before the next check is asked for:
    // something that observes the name could do it too late, and erase the answer of that check.
    fun changeName(name: String) {
        this.name = name
        canAddResult.update { null }
    }

    fun changeFolder(folder: String) {
        this.folder = folder
        canAddResult.update { null }
    }

    suspend fun check() {
        canAddResult.update { null }
        val newResult = validate()
        canAddResult.update { newResult }
    }

    private suspend fun validate(): CanAddResult {
        if (!linkChecker.isValidCredentials(linkChecker.credentials.value)) {
            return CanAddResult.InvalidUrl
        }
        if (!fileNameValid()) {
            return CanAddResult.InvalidFileName
        }
        val name = this.name
        val folder = this.folder
        val file = File(folder, name)
        val duplicateFilterByPath = DuplicateFilterByPath(file)
        val items = downloadSystem
            .getDownloadItemsBy(duplicateFilterByPath::isDuplicate)

//        val fileExists = File(folder, name).exists()

        if (items.isNotEmpty()) {
            return CanAddResult.DownloadAlreadyExists(items.first().id)
        }
        if (!FileUtils.canWriteInThisFolder(folder)) {
            return CanAddResult.CantWriteInThisFolder
        }
//        if((length?:0)>File(folder).length()){
//            return  CanAddResult.NotEnoughMemory
//        }
        return CanAddResult.CanAdd
    }

    private fun fileNameValid(): Boolean {
        return FileNameValidator.isValidFileName(name)
    }


}
