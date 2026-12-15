package com.svdatcore.datload.shared.pagemanager

import com.svdatcore.datload.shared.ui.widget.MessageDialogType
import com.svdatcore.datload.shared.ui.widget.NotificationType
import com.svdatcore.core.util.compose.StringSource

interface NotificationSender {
    fun sendDialogNotification(title: StringSource, description: StringSource, type: MessageDialogType)
    fun sendNotification(tag: Any, title: StringSource, description: StringSource, type: NotificationType)
}
