package com.svdatcore.datload.shared.util.quota

import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.pagemanager.NotificationSender
import com.svdatcore.datload.shared.settings.DataQuotaSettings
import com.svdatcore.datload.shared.ui.widget.NotificationType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/** Without it, the user would not know why the downloads stopped. */
fun DataQuotaGuard.notifyWith(sender: NotificationSender, scope: CoroutineScope) {
    stopped.onEach {
        sender.sendNotification(
            tag = "dataQuota",
            title = Res.string.data_quota_reached.asStringSource(),
            description = DataQuotaSettings.describeStop(it),
            type = NotificationType.Warning,
        )
    }.launchIn(scope)
}
