package com.svdatcore.datload.desktop.actions

import com.svdatcore.datload.desktop.AppComponent
import com.svdatcore.datload.desktop.di.Di
import com.svdatcore.datload.desktop.pages.poweractionalert.PowerActionComponent
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import com.svdatcore.datload.shared.ui.widget.MessageDialogType
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.action.createDummyExceptionAction
import com.svdatcore.datload.shared.action.createDummyMessageAction
import com.svdatcore.core.util.compose.action.AnAction
import com.svdatcore.core.util.compose.action.MenuItem
import com.svdatcore.core.util.compose.action.simpleAction
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.desktop.poweraction.PowerActionConfig
import org.koin.core.component.get

private val appComponent = Di.get<AppComponent>()
val dummyMessage = createDummyMessageAction(appComponent)
val dummyException = createDummyExceptionAction()
val shutdown = simpleAction(
    Res.string.shutdown_now.asStringSource(),
    MyIcons.exit,
) {
    appComponent.initiatePowerAction(
        PowerActionConfig(PowerActionConfig.Type.Shutdown, false),
        PowerActionComponent.PowerActionReason.Unknown
    )
}
