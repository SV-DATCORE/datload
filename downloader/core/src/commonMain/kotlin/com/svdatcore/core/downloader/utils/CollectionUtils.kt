package com.svdatcore.core.downloader.utils

internal fun <T>MutableList<T>.swap(
    index: Int,toPosition: Int
): MutableList<T> =apply {
    val p=set(toPosition,this[index])
    set(index,p)
}
