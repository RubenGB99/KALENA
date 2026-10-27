package com.rubengb.kalena.player

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.rubengb.kalena.BuildConfig
import com.rubengb.kalena.KalenaApp
import com.rubengb.kalena.data.jellyfin.JellyfinUrls
import com.rubengb.kalena.domain.model.ArtworkRef
import okhttp3.Request
import java.io.File
import java.io.FileNotFoundException

/**
 * Serves cover art as `content://` URIs. The notification, lock screen and especially Android
 * Auto load artwork themselves, so they cannot use our virtual-host URLs (which need the
 * Jellyfin token and the active endpoint). Images are fetched through the app's HTTP client
 * and cached on disk. Only images are exposed.
 */
class ArtworkProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw SecurityException("read-only")
        val segments = uri.pathSegments
        if (segments.size == 2 && segments[0] == "radio") return radioLogo(segments[1])
        if (segments.size != 2 || segments[0] != "item") throw FileNotFoundException(uri.toString())
        val itemId = segments[1].filter { it.isLetterOrDigit() || it == '-' }
        val tag = uri.getQueryParameter("tag")?.filter { it.isLetterOrDigit() }
        val type = uri.getQueryParameter("type")?.takeIf { it == "Primary" || it == "Backdrop" || it == ArtworkRef.THUMB } ?: "Primary"
        val context = context ?: throw FileNotFoundException()
        val dir = File(context.cacheDir, "artwork").apply { mkdirs() }
        val file = File(dir, "${itemId}_${type}_${tag ?: "none"}.jpg")
        if (!file.exists() || file.length() == 0L) download(itemId, tag, type, file)
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    /**
     * A radio station's logo (notification, lock screen, Android Auto). Only of a station added in
     * Ajustes → Radio, looked up by its uuid: the address is never taken from whoever asks.
     */
    private fun radioLogo(rawUuid: String): ParcelFileDescriptor {
        val uuid = rawUuid.filter { it.isLetterOrDigit() || it == '-' }
        val context = context ?: throw FileNotFoundException()
        val app = context.applicationContext as? KalenaApp ?: throw FileNotFoundException()
        val logo = app.container.radio.find(uuid)?.favicon ?: throw FileNotFoundException()
        val dir = File(context.cacheDir, "artwork").apply { mkdirs() }
        val file = File(dir, "radio_${uuid}_${logo.hashCode().toUInt()}.img")
        if (!file.exists() || file.length() == 0L) fetch(app.container.bareClient, logo, file)
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    private fun download(itemId: String, tag: String?, type: String, target: File) {
        val app = context?.applicationContext as? KalenaApp ?: throw FileNotFoundException()
        val url = JellyfinUrls.image(itemId, tag, SIZE, type)
        fetch(app.container.httpClient, url, target)
    }

    private fun fetch(client: okhttp3.OkHttpClient, url: String, target: File) {
        val request = try { Request.Builder().url(url).build() } catch (e: IllegalArgumentException) { throw FileNotFoundException("URL") }
        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw FileNotFoundException("HTTP ${response.code}")
                val body = response.body ?: throw FileNotFoundException()
                val tmp = File(target.parentFile, target.name + ".tmp")
                tmp.outputStream().use { out -> body.byteStream().copyTo(out) }
                tmp.renameTo(target)
            }
        } catch (e: FileNotFoundException) {
            throw e
        } catch (e: Exception) {
            throw FileNotFoundException(e.javaClass.simpleName)
        }
    }

    override fun getType(uri: Uri): String = "image/jpeg"
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        private const val SIZE = 512
        private val AUTHORITY = BuildConfig.APPLICATION_ID + ".artwork"

        /** The cover standing still: the album's «Miniatura» if it has one. */
        fun uriFor(cover: ArtworkRef): Uri {
            if (cover.type == com.rubengb.kalena.data.radio.Radio.URL_PICTURE) {
                return Uri.Builder().scheme("content").authority(AUTHORITY).appendPath("radio")
                    .appendPath(com.rubengb.kalena.data.radio.Radio.uuidOf(cover.itemId)).build()
            }
            val ref = cover.still()
            return Uri.Builder()
                .scheme("content")
                .authority(AUTHORITY)
                .appendPath("item")
                .appendPath(ref.itemId)
                .apply { ref.tag?.let { appendQueryParameter("tag", it) } }
                .appendQueryParameter("type", ref.type)
                .build()
        }
    }
}
