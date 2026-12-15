package com.svdatcore.datload.shared.util

import com.svdatcore.datload.resources.Res
import com.svdatcore.core.util.compose.asStringSource

val EmptyStringSource = "".asStringSource()

fun Boolean.asToggledStringSource() = when (this) {
    true -> Res.string.enabled
    false -> Res.string.disabled
}.asStringSource()
