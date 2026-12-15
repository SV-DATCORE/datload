package com.svdatcore.datload.android.pages.home

import androidx.compose.runtime.Composable
import com.svdatcore.core.util.compose.IconSource
import com.svdatcore.datload.shared.util.FileIconProvider
import com.svdatcore.datload.shared.util.category.DefaultCategories
import com.svdatcore.datload.shared.util.ui.icon.MyIcons

internal val testCategories = DefaultCategories(MyIcons) { "/downloads" }

/** Finds icons like the app does, with the default categories only. */
internal object FakeFileIconProvider : FileIconProvider {
    override fun getIcon(fileName: String): IconSource =
        testCategories.getCategoryOfFileName(fileName)?.let { MyIcons.resolve(it.icon) } ?: MyIcons.file

    @Composable
    override fun rememberIcon(fileName: String): IconSource = getIcon(fileName)
}
