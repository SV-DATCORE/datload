package com.svdatcore.core.util

fun <T> MutableList<T>.swap(
    index: Int, toPosition: Int
): MutableList<T> = apply {
    val p = set(toPosition, this[index])
    set(index, p)
}

fun <T> List<T>.swapped(index: Int, toPosition: Int): List<T> {
    val l = toMutableList()
    l.swap(index, toPosition)
    return l.toList()
}

fun <T> List<T>.shifted(index: Int, delta: Int): List<T> {
    val indices = indices
    require(index in indices)
    val newPosition = index + delta
    require(newPosition in indices)
    val l = toMutableList()
    l.add(newPosition, l.removeAt(index))
    return l.toList()
}
