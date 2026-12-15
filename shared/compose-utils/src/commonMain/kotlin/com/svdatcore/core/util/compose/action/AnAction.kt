package com.svdatcore.core.util.compose.action

import com.svdatcore.core.util.compose.IconSource
import com.svdatcore.core.util.compose.StringSource

abstract class AnAction(
    title: StringSource,
    icon: IconSource? = null,
) : MenuItem.SingleItem(
    title = title,
    icon = icon,
) {
    override fun onClick() = actionPerformed()

    abstract fun actionPerformed()
}

abstract class AToggleableAction(
    title: StringSource,
    icon: IconSource? = null,
) : MenuItem.ToggleableItem(
    title = title,
    icon = icon,
) {
    override fun onClick() = actionPerformed()

    abstract fun actionPerformed()
}


