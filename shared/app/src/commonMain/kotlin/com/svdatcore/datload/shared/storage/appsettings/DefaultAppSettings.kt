package com.svdatcore.datload.shared.storage.appsettings

import com.svdatcore.datload.shared.storage.SpeedLimitMode
import com.svdatcore.datload.shared.storage.SupportedSizeUnits
import com.svdatcore.datload.shared.util.ApiKeyUtil
import com.svdatcore.datload.shared.util.downloadlocation.PlatformDownloadLocationProvider
import com.svdatcore.core.downloader.DownloadSettings

expect object PlatformDefaultSettings : DefaultAppSettings

abstract class DefaultAppSettings {
    open val theme: String get() = "datload_dark"
    open val defaultDarkTheme: String get() = "datload_dark"
    open val defaultLightTheme: String get() = "datload_light"
    open val language: String? get() = null
    open val font: String? get() = null
    open val uiScale: Float? get() = null
    open val showIconLabels: Boolean get() = true
    open val useRelativeDateTime: Boolean get() = true
    open val threadCount: Int get() = DownloadSettings.DEFAULT_THREAD_COUNT
    open val maxConcurrentDownloads: Int get() = 3
    open val maxDownloadRetryCount: Int get() = 3
    open val dynamicPartCreation: Boolean get() = true
    open val useServerLastModifiedTime: Boolean get() = false
    open val appendExtensionToIncompleteDownloads: Boolean get() = false
    abstract val useSparseFileAllocation: Boolean
    open val useAverageSpeed: Boolean get() = true
    open val showDownloadProgressDialog: Boolean get() = true
    open val showDownloadCompletionDialog: Boolean get() = true
    open val useSpeedLimit: SpeedLimitMode get() = SpeedLimitMode.Disabled
    open val speedLimit: Long get() = 256 * 1024
    open val minPartSize: Long get() = DownloadSettings.DEFAULT_MIN_PART_SIZE
    open val autoStartOnBoot: Boolean get() = true
    open val automaticUpdates: Boolean get() = true
    open val notificationSound: Boolean get() = true
    open val generalNotificationSound: String get() = ""
    open val successNotificationSound: String get() = ""
    open val errorNotificationSound: String get() = ""
    open val addedNotificationSound: String get() = ""
    open val popupNotificationSound: String get() = ""
    open val defaultDownloadFolder: String
        get() = PlatformDownloadLocationProvider.instance.getDownloadLocation()
            .resolve("Datload").canonicalFile.absolutePath
    open val apiEnabled: Boolean get() = true
    open val apiPort: Int get() = 15151
    open val apiAuthEnabled: Boolean get() = false
    open val apiAuthKey: String get() = ApiKeyUtil.generateKey()
    open val trackDeletedFilesOnDisk: Boolean get() = false
    open val deletePartialFileOnDownloadCancellation: Boolean get() = false
    open val sizeUnit: SupportedSizeUnits get() = SupportedSizeUnits.BinaryBytes
    open val speedUnit: SupportedSizeUnits get() = SupportedSizeUnits.BinaryBytes
    open val ignoreSSLCertificates: Boolean get() = false
    open val useCategoryByDefault: Boolean get() = true
    open val userAgent: String get() = ""
    open val blockAddWhenLoading: Boolean get() = true
}
