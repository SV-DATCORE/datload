package com.svdatcore.datload.shared.storage

import com.svdatcore.datload.resources.Res
import com.svdatcore.core.util.compose.StringSource
import com.svdatcore.core.util.compose.asStringSource

enum class SpeedLimitMode {
    Disabled,
    Enabled,
    EnabledWhenBessy,
}

fun SpeedLimitMode.asShortStringSource(): StringSource = when (this) {
    SpeedLimitMode.Disabled -> Res.string.disabled
    SpeedLimitMode.Enabled -> Res.string.enabled
    SpeedLimitMode.EnabledWhenBessy -> Res.string.enabled_when_bessy
}.asStringSource()
fun SpeedLimitMode.asLongStringSource(): StringSource = when (this) {
    SpeedLimitMode.Disabled -> Res.string.unlimited
    SpeedLimitMode.Enabled -> Res.string.limited
    SpeedLimitMode.EnabledWhenBessy -> Res.string.settings_global_speed_limiter_enabled_describe_when_bessy
}.asStringSource()
