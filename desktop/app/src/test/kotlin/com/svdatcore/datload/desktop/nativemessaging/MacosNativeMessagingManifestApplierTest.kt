package com.svdatcore.datload.desktop.nativemessaging

import com.svdatcore.datload.desktop.utils.AppInfo
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import kotlinx.serialization.json.Json
import java.io.File

class MacosNativeMessagingManifestApplierTest : FunSpec({
    val manifests = NativeMessagingManifests(
        firefoxNativeMessagingManifest = FirefoxNativeMessagingManifest("n", "d", "/app", "stdio", listOf("firefox@id")),
        chromeNativeMessagingManifest = ChromeNativeMessagingManifest("n", "d", "/app", "stdio", listOf("chrome://id")),
    )

    fun File.manifests() = walk().filter { it.isFile }.map { it.relativeTo(this).invariantSeparatorsPath }.toList()
    fun manifestOf(browser: String) = "$browser/NativeMessagingHosts/${AppInfo.packageName}.json"

    test("Edge and Vivaldi get the manifest only when they are there") {
        val home = tempdir()
        val support = home.resolve("Library/Application Support")
        val applier = MacosNativeMessagingManifestApplier(Json, home.path)

        applier.updateManifests(manifests)
        val always = listOf(manifestOf("Mozilla"), manifestOf("Google/Chrome"), manifestOf("Chromium"))
        support.manifests() shouldContainExactlyInAnyOrder always
        support.list().orEmpty().toList() shouldContainExactlyInAnyOrder listOf("Mozilla", "Google", "Chromium")

        support.resolve("Microsoft Edge").mkdirs()
        support.resolve("Vivaldi").mkdirs()
        applier.updateManifests(manifests)
        support.manifests() shouldContainExactlyInAnyOrder
                always + listOf(manifestOf("Microsoft Edge"), manifestOf("Vivaldi"))

        applier.removeManifests()
        support.manifests().shouldBeEmpty()
    }
})
