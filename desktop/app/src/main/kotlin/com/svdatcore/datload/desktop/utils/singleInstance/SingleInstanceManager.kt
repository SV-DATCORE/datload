package com.svdatcore.datload.desktop.utils.singleInstance

import com.svdatcore.datload.desktop.utils.AppInfo
import com.svdatcore.datload.desktop.utils.closeDataDirToOtherAccounts
import okio.Path

class SingleInstanceManager private constructor(baseFolder: Path) {
    private val locker by lazy {
        SingleAppInstanceLocker(baseFolder / "app.lock")
    }
    private val server by lazy {
        SingleInstanceServer(baseFolder / "app.port", baseFolder / "app.secret")
    }

    fun singleInstanceService() = server.singleInstanceService()
    fun appIPCService() = server.appIPCService()

    fun awokenAppSingleInstanceService() = IPCServiceProviderAwakerSupport(
        IPCServiceProvider.from { singleInstanceService() }
    )

    fun awokenAppIPCService() = IPCServiceProviderAwakerSupport(
        IPCServiceProvider.from { appIPCService() }
    )

    @Throws(AnotherInstanceIsRunning::class)
    fun lockInstance() {
        locker.tryLockInstance()

        // the settings contain the key of the API, which can add downloads like the secret of the server
        AppInfo.closeDataDirToOtherAccounts()

        // we are alone so we create the server
        server.start()
    }

    suspend fun awakeMainInstance() {
        EnsureAppIsAwake.awakeTheApp()
    }

    companion object {
        private val instance by lazy {
            SingleInstanceManager(AppInfo.definedPaths.configDir)
        }

        fun get(): SingleInstanceManager = instance
    }
}
