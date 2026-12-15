package com.svdatcore.datload.shared.pages.home

import com.svdatcore.core.util.compose.StringSource

data class CopyDownloadAsQRCode(
    val title: StringSource,
    val qrCode: String,
)
