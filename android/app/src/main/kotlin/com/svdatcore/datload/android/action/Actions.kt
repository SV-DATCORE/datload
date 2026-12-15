package com.svdatcore.datload.android.action

import com.svdatcore.datload.android.util.pagemanager.IBrowserPageManager
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import com.svdatcore.core.util.compose.action.AnAction
import com.svdatcore.core.util.compose.action.simpleAction
import com.svdatcore.core.util.compose.asStringSource

fun createOpenBrowserAction(
    browserPageManager: IBrowserPageManager,
): AnAction {
    return simpleAction(
        Res.string.browser.asStringSource(),
        MyIcons.earth,
    ) {
        browserPageManager.openBrowser(null)
    }
}
