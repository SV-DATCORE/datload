package com.svdatcore.datload.updateapplier

import com.svdatcore.core.util.platform.Arch
import com.svdatcore.core.util.platform.Platform
import com.svdatcore.datload.updatechecker.UpdateInfo
import com.svdatcore.datload.updatechecker.UpdateSource
import io.github.z4kn4fein.semver.Version
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private object AlwaysPrepared : UpdatePreparer, UpdatePreparer.PreparedUpdate {
    override fun isValid() = true
    override suspend fun prepareUpdate(source: UpdateSource) = this
    override suspend fun disposeAllUpdates() = Unit
    override fun accept(updateSource: UpdateSource) = true
}

private class FakeApplier(
    override val installationStopsTheApp: Boolean,
    private val sources: List<UpdateSource> = listOf(source),
) : BaseUpdateApplier() {
    var installations = 0
    var lastRequest: AfterUpdate? = null
    var failure: Exception? = null

    override fun updateSupported() = true
    override fun getUpdatePreparer() = AlwaysPrepared
    override fun getBestDownloadSource(updateInfo: UpdateInfo) = updateInfo.updateSource.first()
    override fun getUpdateInstaller(preparedUpdate: UpdatePreparer.PreparedUpdate) = object : UpdateInstaller {
        override fun installUpdate(afterUpdate: AfterUpdate, canStopApp: () -> Boolean): Boolean {
            if (!canStopApp()) return false
            installations++
            lastRequest = afterUpdate
            failure?.let { throw it }
            return true
        }
    }

    val info = UpdateInfo(Version.parse("2.0.0"), Platform.Desktop.Linux, Arch.X64, sources, "")
    suspend fun update() = applyUpdate(info)
}

private val source = UpdateSource.DirectDownloadLink("https://example.com/app", "app", null, null)

class BaseUpdateApplierTest : FunSpec({
    test("the user can open the installer again after refusing the update") {
        val applier = FakeApplier(installationStopsTheApp = false)
        applier.update()
        applier.update()
        applier.installations shouldBe 2
    }

    test("a second installation is not started while the first one is about to stop the app") {
        val applier = FakeApplier(installationStopsTheApp = true)
        applier.update()
        applier.update()
        applier.installations shouldBe 1
    }

    test("the user can try again when the installation can't start") {
        val applier = FakeApplier(installationStopsTheApp = true)
        applier.failure = IllegalStateException("the disk is full")
        shouldThrow<RuntimeException> { applier.update() }
        applier.failure = null
        applier.update()
        applier.installations shouldBe 2
    }

    test("a prepared update is only installed when it is asked, once") {
        val applier = FakeApplier(installationStopsTheApp = true)
        val update = applier.prepareUpdate(applier.info)!!
        applier.installations shouldBe 0

        update.install(AfterUpdate.StayInBackground) { false } shouldBe InstallationResult.Postponed
        update.install(AfterUpdate.StayInBackground) shouldBe InstallationResult.Started
        update.install(AfterUpdate.StayClosed) shouldBe InstallationResult.Impossible

        applier.installations shouldBe 1
        applier.lastRequest shouldBe AfterUpdate.StayInBackground
    }

    test("the user can try again when there is no file for this computer") {
        val applier = FakeApplier(installationStopsTheApp = true, sources = emptyList())
        repeat(2) {
            shouldThrow<NoSuchElementException> { applier.update() }
        }
    }
})
