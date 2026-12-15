package com.svdatcore.datload.desktop.pages.category

import com.svdatcore.datload.shared.pagemanager.CategoryDialogManager
import com.svdatcore.datload.shared.pages.category.CategoryComponent
import kotlinx.coroutines.flow.StateFlow

interface DesktopCategoryDialogManager : CategoryDialogManager {
    val openedCategoryDialogs: StateFlow<List<CategoryComponent>>
    fun closeCategoryDialog(categoryId: Long)
}
