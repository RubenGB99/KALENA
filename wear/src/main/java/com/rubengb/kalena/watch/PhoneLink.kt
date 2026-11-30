package com.rubengb.kalena.watch

import android.content.Context
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import com.rubengb.kalena.wearlink.WearControl
import com.rubengb.kalena.wearlink.WearCoverRequest
import com.rubengb.kalena.wearlink.WearItem
import com.rubengb.kalena.wearlink.WearJson
import com.rubengb.kalena.wearlink.WearPageRequest
import com.rubengb.kalena.wearlink.WearPaths
import com.rubengb.kalena.wearlink.WearPlayRequest
import com.rubengb.kalena.wearlink.WearResponse
import com.rubengb.kalena.wearlink.WearSearchRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

/** The phone could not be reached: [message] says why, in words for the watch. */
class PhoneUnreachable(message: String) : Exception(message)

/**
 * Talks to Kalena on the phone over Wear OS's own channel (Bluetooth, no internet needed). The
 * phone does everything with its own session; the watch only asks (phase 1).
 */
class PhoneLink(context: Context) {

    private val capabilities = Wearable.getCapabilityClient(context)
    private val messages = Wearable.getMessageClient(context)
    @Volatile private var phone: String? = null

    /** Kalena on the phone, nearby; the one answering last time first. */
    private suspend fun phoneNode(): String {
        phone?.let { return it }
        val nodes = try {
            // With a limit (3.6.10): unanswered, the watch's asking every few seconds stood still on it.
            withTimeoutOrNull(TIMEOUT_MS) { capabilities.getCapability(WearPaths.PHONE_CAPABILITY, CapabilityClient.FILTER_REACHABLE).await() }?.nodes
                ?: emptySet()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptySet()
        }
        val node = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull()
            ?: throw PhoneUnreachable(NO_PHONE)
        phone = node.id
        return node.id
    }

    private suspend fun request(path: String, body: ByteArray = ByteArray(0)): ByteArray {
        val node = phoneNode()
        return try {
            withTimeout(TIMEOUT_MS) { messages.sendRequest(node, path, body).await() }
        } catch (e: TimeoutCancellationException) {
            // Out of time: the phone is far, or Kalena there is busy.
            phone = null
            throw PhoneUnreachable(NO_ANSWER)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            phone = null
            throw PhoneUnreachable(NO_PHONE)
        }
    }

    private suspend fun ask(path: String, body: ByteArray = ByteArray(0)): WearResponse {
        val bytes = request(path, body)
        return WearJson.decodeFromString(WearResponse.serializer(), bytes.decodeToString())
    }

    suspend fun playlists(): WearResponse = ask(WearPaths.PLAYLISTS)

    suspend fun search(query: String): WearResponse =
        ask(WearPaths.SEARCH, WearJson.encodeToString(WearSearchRequest.serializer(), WearSearchRequest(query)).encodeToByteArray())

    suspend fun play(item: WearItem, startIndex: Int = 0, shuffle: Boolean = false, newestFirst: Boolean = false): WearResponse =
        ask(WearPaths.PLAY, WearJson.encodeToString(WearPlayRequest.serializer(), WearPlayRequest(item, startIndex, shuffle, newestFirst)).encodeToByteArray())

    /** Songs [start]… of a playlist. */
    suspend fun playlistPage(id: String, start: Int, limit: Int): WearResponse =
        ask(WearPaths.PLAYLIST, WearJson.encodeToString(WearPageRequest.serializer(), WearPageRequest(id, start, limit)).encodeToByteArray())

    /** Songs [start]… of an artist, by album from the newest (their screen, 1.4.0). */
    suspend fun artistPage(id: String, start: Int, limit: Int): WearResponse =
        ask(WearPaths.ARTIST, WearJson.encodeToString(WearPageRequest.serializer(), WearPageRequest(id, start, limit)).encodeToByteArray())

    /** Songs [start]… of an album, in its order, with track and disc numbers (1.5.0). */
    suspend fun albumPage(id: String, start: Int, limit: Int): WearResponse =
        ask(WearPaths.ALBUM, WearJson.encodeToString(WearPageRequest.serializer(), WearPageRequest(id, start, limit)).encodeToByteArray())

    /** The phone's queue from the song playing, [start]…, each song once (1.5.0). */
    suspend fun queuePage(start: Int, limit: Int): WearResponse =
        ask(WearPaths.QUEUE, WearJson.encodeToString(WearPageRequest.serializer(), WearPageRequest("queue", start, limit)).encodeToByteArray())

    /** The cover of a playlist, album, artist or song (JPEG), or nothing. */
    suspend fun cover(kind: String, id: String, size: Int): ByteArray =
        request(WearPaths.COVER, WearJson.encodeToString(WearCoverRequest.serializer(), WearCoverRequest(kind, id, size)).encodeToByteArray())

    suspend fun control(control: WearControl): WearResponse =
        ask(WearPaths.CONTROL, WearJson.encodeToString(WearControl.serializer(), control).encodeToByteArray())

    suspend fun state(): WearResponse = ask(WearPaths.STATE)

    /** The music to the watch's speaker (1.7.0): the phone pauses and says what to play here. */
    suspend fun handoff(): WearResponse = ask(WearPaths.HANDOFF)

    /** The server's addresses, for the watch's own session (1.8.0). */
    suspend fun servers(): WearResponse = ask(WearPaths.SERVERS)

    /** The phone approves the watch's «Quick Connect» [code] (1.8.0). */
    suspend fun authorize(code: String): WearResponse =
        ask(WearPaths.AUTHORIZE, WearJson.encodeToString(com.rubengb.kalena.wearlink.WearAuthorize.serializer(), com.rubengb.kalena.wearlink.WearAuthorize(code)).encodeToByteArray())

    /** «Reproducir en…»: the phone and the other devices (1.8.0). */
    suspend fun devices(): WearResponse = ask(WearPaths.DEVICES)

    /** The music to the device [id] (1.8.0). */
    suspend fun playOn(id: String): WearResponse =
        ask(WearPaths.PLAY_ON, WearJson.encodeToString(com.rubengb.kalena.wearlink.WearPlayOn.serializer(), com.rubengb.kalena.wearlink.WearPlayOn(id)).encodeToByteArray())

    /** «Tu biblioteca»: the artists or the albums A–Z, a page at a time (1.8.0). */
    suspend fun libraryPage(which: String, start: Int, limit: Int): WearResponse =
        ask(WearPaths.LIBRARY, WearJson.encodeToString(WearPageRequest.serializer(), WearPageRequest(which, start, limit)).encodeToByteArray())

    /** The start by sections (1.8.0). */
    suspend fun home(): WearResponse = ask(WearPaths.HOME)

    /** Where the song is now: favourites and each playlist (1.8.0). */
    suspend fun saved(songId: String): WearResponse =
        ask(WearPaths.SAVED, WearJson.encodeToString(com.rubengb.kalena.wearlink.WearSongRequest.serializer(), com.rubengb.kalena.wearlink.WearSongRequest(songId)).encodeToByteArray())

    /** The song in and out of favourites and playlists (1.8.0). */
    suspend fun save(save: com.rubengb.kalena.wearlink.WearSave): WearResponse =
        ask(WearPaths.SAVE, WearJson.encodeToString(com.rubengb.kalena.wearlink.WearSave.serializer(), save).encodeToByteArray())

    /** The cover [key] (from the state), never «whatever plays now» (point 13). */
    suspend fun art(key: String): ByteArray = request(WearPaths.ART, key.encodeToByteArray())

    companion object {
        private const val TIMEOUT_MS = 15_000L
        const val NO_PHONE = "No encuentro el móvil. Acércalo y abre Kalena en él."
        const val NO_ANSWER = "El móvil no responde. Comprueba que Kalena está abierta en él."
    }
}
