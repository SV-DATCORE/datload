package com.svdatcore.core.downloader.connection

interface UserAgentProvider {
    fun getUserAgent(): String?
}
