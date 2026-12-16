package com.svdatcore.datload.shared.util

import com.svdatcore.datload.shared.BuildConfig
import com.svdatcore.datload.shared.util.BaseConstants
import com.svdatcore.datload.shared.util.BrowserIntegrationModel
import com.svdatcore.datload.shared.util.BrowserType

// Edge and Opera accept the extensions of this store too
private val chromeStoreLink: String? = BuildConfig.INTEGRATION_CHROME_LINK.ifEmpty { null }

object SharedConstants : BaseConstants {
    override val appName: String = BuildConfig.APP_NAME
    override val appDisplayName: String = BuildConfig.APP_DISPLAY_NAME
    override val packageName: String = BuildConfig.PACKAGE_NAME
    override val dataDirName: String = BuildConfig.DATA_DIR_NAME
    override val projectWebsite: String = BuildConfig.PROJECT_WEBSITE
    override val projectTranslations: String = BuildConfig.PROJECT_TRANSLATIONS
    override val projectSourceCode: String = BuildConfig.PROJECT_SOURCE_CODE
    override val donateLink: String = BuildConfig.DONATE_LINK
    override val projectGithubOwner: String = BuildConfig.PROJECT_GITHUB_OWNER
    override val projectGithubRepo: String = BuildConfig.PROJECT_GITHUB_REPO
    override val browserIntegrations: List<BrowserIntegrationModel> = listOf(
        BrowserIntegrationModel(
            BrowserType.Firefox, BuildConfig.INTEGRATION_FIREFOX_LINK
        ),
        BrowserIntegrationModel(
            BrowserType.Chrome, chromeStoreLink
        ),
        BrowserIntegrationModel(
            BrowserType.Edge, BuildConfig.INTEGRATION_EDGE_LINK.ifEmpty { null } ?: chromeStoreLink
        ),
        BrowserIntegrationModel(
            BrowserType.Opera, chromeStoreLink
        ),
    )
    override val telegramChannelUrl: String = BuildConfig.TELEGRAM_CHANNEL
    override val telegramGroupUrl: String = BuildConfig.TELEGRAM_GROUP
    override val firefoxExtensionId: String = BuildConfig.INTEGRATION_FIREFOX_EXTENSION_ID
    override val chromeExtensionOrigins: List<String> = BuildConfig.INTEGRATION_CHROME_EXTENSION_ORIGINS
}
