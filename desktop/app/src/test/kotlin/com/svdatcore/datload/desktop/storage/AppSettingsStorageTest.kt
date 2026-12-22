package com.svdatcore.datload.desktop.storage

import com.svdatcore.core.util.config.datastore.createSchemaBasedDatastore
import com.svdatcore.datload.shared.storage.appsettings.DesktopSettingsSchema
import com.svdatcore.datload.shared.util.ApiKeyUtil
import com.svdatcore.datload.shared.util.schemakt.initializeForDatload
import io.github.amir1376.schemakt.Schema
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldHaveLength
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.serialization.json.Json
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import java.io.File
import kotlin.time.Duration.Companion.seconds

class AppSettingsStorageTest : FunSpec({
    val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }
    val scope = CoroutineScope(SupervisorJob())

    beforeSpec {
        Schema.initializeForDatload()
        startKoin { modules(module { single { scope } }) }
    }
    afterSpec {
        stopKoin()
        scope.cancel()
    }

    fun open(file: File) = AppSettingsStorage(createSchemaBasedDatastore(file, json, DesktopSettingsSchema))

    /** the same file can't be opened twice by one program, so the next start of the app uses a copy */
    fun File.asNextStart(): File = copyTo(resolveSibling("next-$name"))

    test("the generated key of the API is the same after a restart, even when no setting was changed") {
        val file = tempdir().resolve("appSettings.json")
        val key = open(file).apiAuthKey.value
        key shouldHaveLength ApiKeyUtil.DEFAULT_KEY_LENGTH

        eventually(10.seconds) { file.exists() shouldBe true }

        open(file.asNextStart()).apiAuthKey.value shouldBe key
    }

    test("a file saved without key gets one, and keeps its settings") {
        val file = tempdir().resolve("appSettings.json").apply { writeText("""{"threadCount":3}""") }
        val key = open(file).apiAuthKey.value

        eventually(10.seconds) { file.readText().contains(key) shouldBe true }

        val nextStart = open(file.asNextStart())
        nextStart.apiAuthKey.value shouldBe key
        nextStart.threadCount.value shouldBe 3
    }

    test("the key that the user already has is not changed") {
        val file = tempdir().resolve("appSettings.json").apply { writeText("""{"apiAuthKey":"my key"}""") }
        open(file).apiAuthKey.value shouldBe "my key"
    }
})
