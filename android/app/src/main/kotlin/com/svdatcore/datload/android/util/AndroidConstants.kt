package com.svdatcore.datload.android.util

object AndroidConstants {
    const val SERVICE_NOTIFICATION_ID = 1
    const val NOTIFICATION_DOWNLOAD_CHANEL_ID = "downloads"
    const val NOTIFICATION_DOWNLOAD_CHANEL_NAME = "Download Manager Service"

    const val NOTIFICATION_CRASH_REPORT_CHANEL_ID = "crashReport"
    const val NOTIFICATION_CRASH_REPORT_CHANEL_NAME = "Crash Report"

    object Intents {
        private const val prefix = "com.svdatcore.datload."
        const val STOP_ALL_ACTION = prefix + "STOP_ALL"
        const val STOP_ACTION = prefix + "STOP"
        const val RESUME_ACTION = prefix + "RESUME"
        const val NOTIFICATION_DELETED = prefix + "NOTIFICATION_DELETED"

        const val DOWNLOAD_ID = "downloadId"
        const val EXIT_ACTION = prefix + "EXIT"
    }

}
