package com.svdatcore.datload.desktop.antivirus

import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.compose.asStringSourceWithARgs
import com.svdatcore.core.util.compose.combineStringSources
import com.svdatcore.datload.desktop.ui.widget.MessageDialogAction
import com.svdatcore.datload.desktop.ui.widget.MessageDialogModel
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.ui.widget.MessageDialogType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Tells the user about a threat, always in a window of its own: the notifications are only seen in the main window,
 * which may be closed.
 *
 * @param delete says false when a file may still be there
 */
class ThreatWarning(
    private val scope: CoroutineScope,
    private val showDialog: (MessageDialogModel) -> Unit,
    private val delete: suspend (AntivirusAlert) -> Boolean,
) {
    fun warnAbout(alert: AntivirusAlert, threat: ScanResult.Threat) = showDialog(
        MessageDialogModel(
            title = Res.string.antivirus_threat.asStringSource(),
            description = Res.string.antivirus_threat_description.asStringSourceWithARgs(
                Res.string.antivirus_threat_description_createArgs(file = alert.file.name, threat = threat.name ?: "?")
            ),
            type = MessageDialogType.Error,
            action = MessageDialogAction(Res.string.delete.asStringSource()) {
                scope.launch { if (!delete(alert)) warnThatItIsStillThere(alert) }
            },
        )
    )

    /** With its path: the download has left the list, the user has to find the file. */
    private fun warnThatItIsStillThere(alert: AntivirusAlert) = showDialog(
        MessageDialogModel(
            title = Res.string.antivirus_threat.asStringSource(),
            description = listOf(
                Res.string.antivirus_threat_not_deleted.asStringSource(),
                alert.file.path.asStringSource(),
            ).combineStringSources("\n\n"),
            type = MessageDialogType.Error,
        )
    )
}
