package com.svdatcore.core.util.desktop

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.FrameWindowScope
import java.awt.ComponentOrientation
import java.util.*

val LocalFrameWindowScope = compositionLocalOf<FrameWindowScope> {
    error("LocalFrameWindowScope not provided yet")
}

val GlobalLayoutDirection get() = Locale.getDefault().layoutDirection
val Locale.layoutDirection: LayoutDirection
    get() = ComponentOrientation.getOrientation(this).layoutDirection

val ComponentOrientation.layoutDirection: LayoutDirection
    get() = when {
        isLeftToRight -> LayoutDirection.Ltr
        isHorizontal -> LayoutDirection.Rtl
        else -> LayoutDirection.Ltr
    }
