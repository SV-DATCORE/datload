package com.svdatcore.datload

import com.svdatcore.datload.updateapplier.ReadyUpdate
import com.svdatcore.datload.updateapplier.UpdateApplier
import com.svdatcore.datload.updatechecker.UpdateChecker
import com.svdatcore.datload.updatechecker.UpdateInfo
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

sealed interface UpdateCheckStatus {
    data object IDLE : UpdateCheckStatus
    data object NoUpdate : UpdateCheckStatus
    data object NewUpdate : UpdateCheckStatus
    data class Error(val e: Throwable) : UpdateCheckStatus
    data object Checking : UpdateCheckStatus
}

class UpdateManager(
    private val updateChecker: UpdateChecker,
    private val updateApplier: UpdateApplier,
) {
    private var _newVersionData: MutableStateFlow<UpdateInfo?> = MutableStateFlow(null)
    val newVersionData = _newVersionData.asStateFlow()
    private val _updateCheckStatus: MutableStateFlow<UpdateCheckStatus> = MutableStateFlow(UpdateCheckStatus.IDLE)
    val updateCheckStatus = _updateCheckStatus.asStateFlow()

    private val _proposals = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** each time that [newVersionData] has to be shown without a request of the user */
    val proposals = _proposals.asSharedFlow()
    suspend fun cleanDownloadedFiles() {
        runCatching {
            updateApplier.cleanup()
        }.onFailure {
            it.printStackTrace()
        }
    }

    fun isUpdateSupported(): Boolean {
        return updateApplier.updateSupported()
    }

    suspend fun checkForUpdate(): UpdateInfo? {
        val newUpdateCheck = try {
            _updateCheckStatus.update { UpdateCheckStatus.Checking }
            val checkedData = updateChecker.check()
            _updateCheckStatus.value = if (checkedData == null) {
                UpdateCheckStatus.NoUpdate
            } else {
                UpdateCheckStatus.NewUpdate
            }
            checkedData
        } catch (e: Exception) {
            _updateCheckStatus.update { UpdateCheckStatus.Error(e) }
            null
        }
        _newVersionData.update { newUpdateCheck }
        return newUpdateCheck
    }

    /** Same as [checkForUpdate], when the user has asked for nothing: the screen doesn't change. */
    suspend fun findUpdate(): UpdateInfo? = updateChecker.check()

    suspend fun prepareUpdate(updateInfo: UpdateInfo): ReadyUpdate? = updateApplier.prepareUpdate(updateInfo)

    /** Shows an update to the user, who decides. */
    fun propose(updateInfo: UpdateInfo) {
        _newVersionData.value = updateInfo
        _proposals.tryEmit(Unit)
    }

    suspend fun update() {
        _newVersionData.value?.let {
            if (updateApplier.updateSupported()) {
                updateApplier.applyUpdate(it)
            }
        }
    }

    // TODO add onAfter update installed
    // ...
}
