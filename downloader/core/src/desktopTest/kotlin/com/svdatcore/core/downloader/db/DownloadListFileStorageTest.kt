package com.svdatcore.core.downloader.db

import com.svdatcore.core.downloader.downloaditem.IDownloadItem
import com.svdatcore.core.downloader.downloaditem.http.HttpDownloadItem
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class DownloadListFileStorageTest : FunSpec({
    val folder = tempdir()

    fun storage(name: String, serializer: KSerializer<HttpDownloadItem> = HttpDownloadItem.serializer()) =
        DownloadListFileStorage(
            downloadListFolder = folder.resolve(name),
            fileSaver = TransactionalFileSaver(Json {
                serializersModule = SerializersModule {
                    polymorphic(IDownloadItem::class) { subclass(HttpDownloadItem::class, serializer) }
                }
            }),
        )

    fun item(id: Long) = HttpDownloadItem(link = "http://localhost/$id", id = id, folder = "out", name = "$id")

    test("the last id is found again when its file is lost, whatever else is in the folder") {
        folder.resolve("lost").mkdirs()
        storage("lost").run {
            add(item(3))
            add(item(12))
            folder.resolve("lost/12 (copy).json").writeText("{}")
            folder.resolve("lost/last_id.txt").delete() shouldBe true

            getLastId() shouldBe 12
        }
    }

    test("the first download gets its id even if the folder does not exist") {
        storage("missing/list").getLastId() shouldBe -1
    }

    test("a list which can't be read is an error, not an empty list") {
        folder.resolve("file").writeText("")

        shouldThrow<IOException> { storage("file").getLastId() }.message shouldBe
                "can't read the list of the downloads in ${folder.resolve("file")}"
    }

    test("a download deleted while it is being saved does not come back") {
        val isSaving = CountDownLatch(1)
        val canGoOn = CountDownLatch(1)
        val slowSerializer = object : KSerializer<HttpDownloadItem> by HttpDownloadItem.serializer() {
            override fun serialize(encoder: Encoder, value: HttpDownloadItem) {
                isSaving.countDown()
                canGoOn.await(10, TimeUnit.SECONDS)
                HttpDownloadItem.serializer().serialize(encoder, value)
            }
        }
        folder.resolve("deleted").mkdirs()
        val storage = storage("deleted", slowSerializer)
        val change = launch(Dispatchers.IO) { storage.update(item(1)) }
        isSaving.await(10, TimeUnit.SECONDS) shouldBe true

        val removal = launch(start = CoroutineStart.UNDISPATCHED) { storage.removeById(1) }
        canGoOn.countDown()
        change.join()
        removal.join()

        folder.resolve("deleted/1.json").exists() shouldBe false
    }
})
