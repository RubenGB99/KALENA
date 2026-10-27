package com.rubengb.kalena.data.jellyfin

import com.rubengb.kalena.data.network.VirtualHost

/**
 * Builds URLs on the virtual host. They never contain the access token (it travels in the
 * Authorization header added by the HTTP client) and they stay valid when the app switches
 * between the LAN and WAN endpoints, which also keeps image caches valid across networks.
 */
object JellyfinUrls {

    /** A picture that is not Jellyfin's (a radio station's logo): its whole address is the tag. */
    private const val URL_PICTURE = com.rubengb.kalena.data.radio.Radio.URL_PICTURE

    fun image(itemId: String, tag: String?, maxSize: Int, type: String = "Primary"): String = if (type == URL_PICTURE && tag != null) tag else buildString {
        append(VirtualHost.BASE_URL).append("Items/").append(itemId).append("/Images/").append(type)
        append("?maxWidth=").append(maxSize).append("&maxHeight=").append(maxSize).append("&quality=90")
        if (tag != null) append("&tag=").append(tag)
    }

    /** The picture exactly as it was uploaded (no resizing: an animated cover keeps moving). */
    fun originalImage(itemId: String, tag: String?, type: String = "Primary"): String = if (type == URL_PICTURE && tag != null) tag else buildString {
        append(VirtualHost.BASE_URL).append("Items/").append(itemId).append("/Images/").append(type)
        if (tag != null) append("?tag=").append(tag)
    }

    fun userImage(userId: String, tag: String?): String = buildString {
        append(VirtualHost.BASE_URL).append("UserImage?userId=").append(userId)
        if (tag != null) append("&tag=").append(tag)
    }

    /** Original file, byte-exact, no transcoding (supports HTTP range requests / seeking). */
    fun staticStream(itemId: String): String =
        "${VirtualHost.BASE_URL}Audio/$itemId/stream?static=true&mediaSourceId=$itemId"

    /** Server-side AAC transcode delivered as HLS so that seeking works reliably. */
    fun hlsTranscode(itemId: String, bitrate: Int, playSessionId: String, deviceId: String): String =
        "${VirtualHost.BASE_URL}Audio/$itemId/master.m3u8" +
            "?mediaSourceId=$itemId&audioCodec=aac&audioBitRate=$bitrate&maxAudioChannels=2" +
            "&transcodingMaxAudioChannels=2&segmentContainer=ts&playSessionId=$playSessionId&deviceId=$deviceId"

    /**
     * Whole-file conversion done by Jellyfin (used for downloads below "Original"): constant
     * bitrate MP3, which every Android version can play and seek.
     */
    fun progressiveMp3(itemId: String, bitrate: Int, deviceId: String): String =
        "${VirtualHost.BASE_URL}Audio/$itemId/stream.mp3" +
            "?mediaSourceId=$itemId&container=mp3&audioCodec=mp3&audioBitRate=$bitrate&maxAudioChannels=2" +
            "&static=false&deviceId=$deviceId"

    const val SOCKET_URL = "ws://${VirtualHost.HOST}/socket"
}
