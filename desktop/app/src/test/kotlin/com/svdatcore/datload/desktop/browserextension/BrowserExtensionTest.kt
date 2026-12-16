package com.svdatcore.datload.desktop.browserextension

import com.svdatcore.datload.shared.util.BrowserIntegrationModel
import com.svdatcore.datload.shared.util.BrowserType
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private const val STORE_PAGE = "https://store.example/extension"

private val smallPackage = ByteArrayOutputStream().also { bytes ->
    ZipOutputStream(bytes).use { zip ->
        for (name in listOf("manifest.json", "build-id.txt")) {
            zip.putNextEntry(ZipEntry(name))
            zip.write(name.toByteArray())
            zip.closeEntry()
        }
    }
}.toByteArray()

class BrowserExtensionTest : FunSpec({
    fun create(
        directory: File,
        inStore: Set<BrowserType> = emptySet(),
        installed: Set<BrowserType> = setOf(BrowserType.Chrome, BrowserType.Edge),
        openPackage: () -> InputStream? = { smallPackage.inputStream() },
    ) = BrowserExtension(
        files = BrowserExtensionFiles(directory.resolve("extension"), openPackage = openPackage),
        integrations = listOf(BrowserType.Chrome, BrowserType.Edge, BrowserType.Opera, BrowserType.Firefox)
            .map { type -> BrowserIntegrationModel(type, STORE_PAGE.takeIf { type in inStore }) },
        guideShownFile = directory.resolve("system/guide-shown"),
        isInstalled = { it in installed },
    )

    test("the guide is offered once, even after a restart") {
        val directory = tempdir()
        val extension = create(directory).apply { boot() }
        extension.takeGuideOffer() shouldBe true
        extension.takeGuideOffer() shouldBe false
        create(directory).apply { boot() }.takeGuideOffer() shouldBe false
    }

    test("the guide waits for the first time the app is visible: it may start in the background") {
        val directory = tempdir()
        create(directory).boot()
        create(directory).apply { boot() }.takeGuideOffer() shouldBe true
    }

    test("no guide when every browser gets the extension from a store") {
        val inStore = setOf(BrowserType.Chrome, BrowserType.Edge, BrowserType.Opera)
        create(tempdir(), inStore).apply { boot() }.takeGuideOffer() shouldBe false
    }

    test("the guide stays for the browsers without a store") {
        val extension = create(tempdir(), inStore = setOf(BrowserType.Edge)).apply { boot() }
        extension.takeGuideOffer() shouldBe true
        extension.getBrowsersToAddByHand().map { it.type } shouldContainExactly listOf(BrowserType.Chrome)
    }

    test("the guide is offered when the browser is unknown, like Brave or Vivaldi") {
        val extension = create(tempdir(), installed = emptySet()).apply { boot() }
        extension.takeGuideOffer() shouldBe true
        extension.getBrowsersToAddByHand().shouldBeEmpty()
    }

    test("no guide without the files of the extension") {
        create(tempdir()) { null }.apply { boot() }.takeGuideOffer() shouldBe false
        create(tempdir()) { throw IOException("damaged") }.apply { boot() }.takeGuideOffer() shouldBe false
    }
})
