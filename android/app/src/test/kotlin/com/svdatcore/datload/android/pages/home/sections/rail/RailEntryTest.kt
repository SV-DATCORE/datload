package com.svdatcore.datload.android.pages.home.sections.rail

import com.svdatcore.core.downloader.db.QueueModel
import com.svdatcore.datload.android.pages.home.HomeComponent.FilterMode
import com.svdatcore.datload.shared.pages.home.category.DefinedStatusCategories
import com.svdatcore.datload.shared.util.category.Category
import io.kotest.matchers.shouldBe
import org.junit.Test

class RailEntryTest {
    private val videos = Category(id = 2, name = "Videos", icon = "", path = "", acceptedFileTypes = listOf("mkv"))

    @Test
    fun `without category the status is the selected entry`() {
        DefinedStatusCategories.values().forEach { status ->
            railEntryOf(FilterMode.Status(status, category = null)) shouldBe RailEntry.Status(status)
        }
    }

    @Test
    fun `a category is the selected entry whatever the status`() {
        DefinedStatusCategories.values().forEach { status ->
            railEntryOf(FilterMode.Status(status, videos)) shouldBe RailEntry.FileCategory(videos.id)
        }
    }

    @Test
    fun `a queue selects the queues entry`() {
        railEntryOf(FilterMode.Queue(QueueModel(id = 4, name = "Night"))) shouldBe RailEntry.Queues
    }

    @Test
    fun `only the full list without search counts as showing everything`() {
        val everything = FilterMode.Status(DefinedStatusCategories.All, category = null)

        everything.showsEveryDownload(search = "") shouldBe true
        everything.showsEveryDownload(search = "  ") shouldBe true
        everything.showsEveryDownload(search = "film") shouldBe false
        everything.copy(category = videos).showsEveryDownload(search = "") shouldBe false
        everything.copy(downloadStatus = DefinedStatusCategories.Finished).showsEveryDownload(search = "") shouldBe false
        FilterMode.Queue(QueueModel(id = 4, name = "Night")).showsEveryDownload(search = "") shouldBe false
    }
}
