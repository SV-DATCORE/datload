package com.svdatcore.datload.integration


data class IntegrationSettings(
    val port: Int,
    val apiKeyEnforced: Boolean,
    val apiKey: String?,
    /** addresses of the browser extensions that can send downloads, like `chrome-extension://<id>/` */
    val extensionOrigins: List<String>,
)
