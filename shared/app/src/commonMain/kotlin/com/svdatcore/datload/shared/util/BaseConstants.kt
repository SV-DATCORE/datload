package com.svdatcore.datload.shared.util

interface BaseConstants {
    val appName: String
    val appDisplayName: String
    val packageName: String
    val dataDirName: String
    val projectWebsite: String
    val projectSourceCode: String
    val projectGithubOwner: String
    val projectGithubRepo: String
    val browserIntegrations: List<BrowserIntegrationModel>
    val firefoxExtensionId: String
    val chromeExtensionOrigins: List<String>
}
