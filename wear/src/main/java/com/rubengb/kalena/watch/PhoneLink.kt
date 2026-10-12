package com.rubengb.kalena.watch

import android.content.Context
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import com.rubengb.kalena.wearlink.WearControl
import com.rubengb.kalena.wearlink.WearItem
import com.rubengb.kalena.wearlink.WearJson
import com.rubengb.kalena.wearlink.WearPaths
import com.rubengb.kalena.wearlink.WearPlayRequest
import com.rubengb.kalena.wearlink.WearResponse
import com.rubengb.kalena.wearlink.WearSearchRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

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
            capabilities.getCapability(WearPaths.PHONE_CAPABILITY, CapabilityClient.FILTER_REACHABLE).await().nodes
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

    suspend fun play(item: WearItem): WearResponse =
        ask(WearPaths.PLAY, WearJson.encodeToString(WearPlayRequest.serializer(), WearPlayRequest(item)).encodeToByteArray())

    suspend fun control(control: WearControl): WearResponse =
        ask(WearPaths.CONTROL, WearJson.encodeToString(WearControl.serializer(), control).encodeToByteArray())

    suspend fun state(): WearResponse = ask(WearPaths.STATE)

    /** The cover of what is playing (JPEG), or nothing. */
    suspend fun art(): ByteArray = request(WearPaths.ART)

    companion object {
        private const val TIMEOUT_MS = 15_000L
        const val NO_PHONE = "No encuentro el móvil. Acércalo y abre Kalena en él."
        const val NO_ANSWER = "El móvil no responde. Comprueba que Kalena está abierta en él."
    }
}
