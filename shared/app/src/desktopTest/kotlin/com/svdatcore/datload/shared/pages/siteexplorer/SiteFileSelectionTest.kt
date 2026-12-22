package com.svdatcore.datload.shared.pages.siteexplorer

import com.svdatcore.datload.shared.pages.siteexplorer.SiteFileSelection.Filter
import com.svdatcore.datload.shared.util.category.Category
import com.svdatcore.datload.shared.util.siteexplorer.SiteFile
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class SiteFileSelectionTest : FunSpec({
    fun file(name: String) = SiteFile(link = "https://a.example/files/$name", name = name, page = "https://a.example/")
    val pictures = Category(id = 4, name = "Pictures", icon = "", path = "", acceptedFileTypes = listOf("png", "jpg"))
    // the user can create a category without any file type, it accepts everything
    val anything = Category(id = 9, name = "Mine", icon = "", path = "")
    val selection = SiteFileSelection(
        files = listOf("cat.png", "dog.JPG", "book.pdf").map(::file),
        categories = listOf(anything, pictures),
    )

    test("the files are counted by category") {
        selection.kinds.map { it.category?.name to it.count } shouldBe listOf("Pictures" to 2, null to 1)
        selection.copy(filter = Filter.OfCategory(4)).visible.map { it.name } shouldBe listOf("cat.png", "dog.JPG")
        selection.copy(filter = Filter.OfCategory(null)).visible.map { it.name } shouldBe listOf("book.pdf")
    }

    test("every searched word must be there") {
        selection.copy(searched = "FILES  cat ").visible.map { it.name } shouldBe listOf("cat.png")
        selection.copy(searched = "cat dog").visible.size shouldBe 0
    }

    test("only what is visible and checked is downloaded") {
        val all = selection.chooseVisible(true)
        all.isEverythingChosen shouldBe true
        all.copy(filter = Filter.OfCategory(4)).toDownload.size shouldBe 2
        all.choose(file("cat.png").link, false).toDownload.map { it.name } shouldBe listOf("dog.JPG", "book.pdf")
        all.copy(filter = Filter.OfCategory(4)).chooseVisible(false).copy(filter = Filter.Everything)
            .toDownload.map { it.name } shouldBe listOf("book.pdf")
        SiteFileSelection().isEverythingChosen shouldBe false
    }
})
