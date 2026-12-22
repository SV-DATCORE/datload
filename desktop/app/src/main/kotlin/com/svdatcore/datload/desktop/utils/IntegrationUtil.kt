package com.svdatcore.datload.desktop.utils


object IntegrationPortBroadcaster {
    const val INTEGRATION_DISABLED=-1
    const val INTEGRATION_UNKNOWN=-2

    private var port:Int=INTEGRATION_UNKNOWN
    fun isInitialized(): Boolean {
        return port!=INTEGRATION_UNKNOWN
    }

    fun setIntegrationPortInFile(portNumber: Int?) {
        port = portNumber ?: INTEGRATION_DISABLED
    }

    fun getIntegrationPort(): Int {
        return port
    }
}
