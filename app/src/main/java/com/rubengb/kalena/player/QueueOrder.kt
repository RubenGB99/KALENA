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
