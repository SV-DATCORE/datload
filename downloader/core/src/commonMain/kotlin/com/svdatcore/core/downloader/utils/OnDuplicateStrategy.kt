package com.svdatcore.core.downloader.utils

enum class OnDuplicateStrategy {
    AddNumbered,
    OverrideDownload,
    Abort,;

    companion object{
        fun default() = AddNumbered
    }
}
fun OnDuplicateStrategy?.orDefault() = this?:OnDuplicateStrategy.default()