package com.svdatcore.datload.android.util

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.svdatcore.datload.android.pages.singledownload.SingleDownloadPageActivity

private const val PENDING_INTENT_FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

/**
 * Also the request code of the intents of this notification: Android ignores the extras when it compares
 * two PendingIntents, so with a shared code the buttons of every notification act on the last download.
 */
internal fun notificationIdOfDownload(downloadId: Long): Int {
    return AndroidConstants.SERVICE_NOTIFICATION_ID + 1 + downloadId.hashCode()
}

/** The package makes the broadcast reach the receivers of this app, which are closed to the other apps. */
internal fun notificationActionIntent(
    context: Context,
    action: String,
    downloadId: Long? = null,
): PendingIntent {
    val intent = Intent(action).setPackage(context.packageName)
    if (downloadId == null) {
        return PendingIntent.getBroadcast(
            context, AndroidConstants.SERVICE_NOTIFICATION_ID, intent, PENDING_INTENT_FLAGS
        )
    }
    return PendingIntent.getBroadcast(
        context,
        notificationIdOfDownload(downloadId),
        intent.putExtra(AndroidConstants.Intents.DOWNLOAD_ID, downloadId),
        PENDING_INTENT_FLAGS,
    )
}

internal fun openDownloadIntent(context: Context, downloadId: Long): PendingIntent {
    return PendingIntent.getActivity(
        context,
        notificationIdOfDownload(downloadId),
        SingleDownloadPageActivity.createIntent(
            context = context,
            downloadId = downloadId,
            comingFromOutside = true,
        ),
        PENDING_INTENT_FLAGS,
    )
}
