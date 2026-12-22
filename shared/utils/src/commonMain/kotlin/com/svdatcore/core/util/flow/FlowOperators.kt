@file:Suppress("UNCHECKED_CAST", "unused")

package com.svdatcore.core.util.flow

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.*

fun <T> Flow<T>.saved(count: Int): Flow<List<T>> {
    require(count >= 0)
    return when (count) {
        0 -> emptyFlow()
        else -> scan<T, List<T>>(
            listOf()
        ) { l, v ->
            if (l.size < count) {
                l.plus(v)
            } else {
                l.drop(1).plus(v)
            }
        }.drop(1) // scan emits an initial value (emptyList)
    }
}

fun <T> Flow<List<T>>.pad(capacity: Int, fillAfter: Boolean) = map { actual ->
    val size = actual.size
    if (capacity > size) {
        val pad = List(capacity - size) { null }
        if (fillAfter) actual + pad
        else pad + actual
    } else actual
}

fun <T> Flow<T>.onEachLatest(block: suspend (T) -> Unit) = transformLatest {
    block(it)
    emit(it)
}

fun <T, R> Flow<T>.withPrevious(
    transform: (previous: T?, current: T) -> R,
): Flow<R> {
    return saved(2)
        .pad(2, false)
        .map {
            val previous = it[0]
            val current = it[1] as T
            transform(previous, current)
        }
}

fun <T> Flow<T>.withPrevious(): Flow<Pair<T?, T>> = withPrevious { previous, current -> previous to current }
