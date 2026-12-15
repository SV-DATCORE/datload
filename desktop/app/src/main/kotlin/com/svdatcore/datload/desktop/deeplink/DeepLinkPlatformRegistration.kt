package com.svdatcore.datload.desktop.deeplink

internal interface DeepLinkPlatformRegistration {
    fun canBeRegistered(): Boolean
    fun register()
    fun unregister()
}
