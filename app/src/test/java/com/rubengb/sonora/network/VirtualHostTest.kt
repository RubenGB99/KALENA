package com.rubengb.sonora.network

import com.rubengb.sonora.data.network.VirtualHost
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VirtualHostTest {

    @Test
    fun rewriteKeepsPathQueryAndAddsPrefix() {
        val virtual = "${VirtualHost.BASE_URL}Audio/abc/stream?static=true".toHttpUrl()
        val out = VirtualHost.rewrite(virtual, "https://example.com/jellyfin".toHttpUrl())
        assertEquals("https://example.com/jellyfin/Audio/abc/stream?static=true", out.toString())
    }

    @Test
    fun rewriteWithoutPrefix() {
        val virtual = "${VirtualHost.BASE_URL}System/Info/Public".toHttpUrl()
        val out = VirtualHost.rewrite(virtual, "http://192.168.1.100:8096".toHttpUrl())
        assertEquals("http://192.168.1.100:8096/System/Info/Public", out.toString())
    }

    @Test
    fun normalizeAddsSchemeAndTrimsSlashes() {
        assertEquals("http://192.168.1.100:8096/", VirtualHost.normalizeUserUrl("192.168.1.100:8096/")!!.toString())
        assertEquals("https://example.com/jellyfin", VirtualHost.normalizeUserUrl(" https://example.com/jellyfin/ ")!!.toString())
        assertNull(VirtualHost.normalizeUserUrl(""))
    }
}
