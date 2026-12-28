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

/** [player]'s shuffled order as a list of the queue's indices. */
internal fun shuffledIndices(player: androidx.media3.common.Player): MutableList<Int> {
    val timeline = player.currentTimeline
    val order = mutableListOf<Int>()
    var index = timeline.getFirstWindowIndex(true)
    while (index != androidx.media3.common.C.INDEX_UNSET && order.size < timeline.windowCount) {
        order += index
        index = timeline.getNextWindowIndex(index, androidx.media3.common.Player.REPEAT_MODE_OFF, true)
    }
    return order
}

/**
 * [item] in the place of the one at [index], also in the shuffled order: Media3 puts one whose address
 * is another anywhere in it, and the queue would play in a different order than the one on screen.
 */
internal fun replaceKeepingOrder(player: androidx.media3.exoplayer.ExoPlayer, index: Int, item: androidx.media3.common.MediaItem) {
    val order = if (player.shuffleModeEnabled) shuffledIndices(player) else null
    player.replaceMediaItem(index, item)
    if (order != null && order.size == player.mediaItemCount) {
        player.setShuffleOrder(androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder(order.toIntArray(), System.nanoTime()))
    }
}
