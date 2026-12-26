package com.rubengb.kalena.player

/**
 * [order] (the list's indices in the order they play) with [from] moved to where [to] is: the
 * others keep their order. Null when either is not in it, or they are the same.
 */
internal fun moveInOrder(order: List<Int>, from: Int, to: Int): List<Int>? {
    val f = order.indexOf(from)
    val t = order.indexOf(to)
    if (f < 0 || t < 0 || f == t) return null
    return order.toMutableList().apply {
        removeAt(f)
        add(t, from)
    }
}

/**
 * Where songs added to the queue go (3.16.5, as Apple Music): after yours and before the ones Kalena
 * added by itself at the end, and never before the one sounding. [auto]: whether each song, in the
 * order they play, is one of those; [current]: the place of the one sounding (-1, none).
 */
internal fun endOfYours(auto: List<Boolean>, current: Int): Int = maxOf(auto.indexOfLast { !it } + 1, current + 1)
