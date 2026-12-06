package com.rubengb.kalena.data.repository

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.core.AppException
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.core.outcome
import com.rubengb.kalena.data.cache.JsonDiskCache
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.jellyfin.dto.ClientCapabilitiesDto
import com.rubengb.kalena.data.session.SessionManager
import com.rubengb.kalena.data.settings.SettingsRepository
import com.rubengb.kalena.domain.mapper.toProfile
import com.rubengb.kalena.domain.model.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

class UserRepository(
    private val context: Context,
    private val api: JellyfinApi,
    private val session: SessionManager,
    private val settings: SettingsRepository,
    /** Keeps the last profile so the photo shows at start-up and offline (cleared on logout). */
    private val cache: JsonDiskCache? = null,
) {
    private val _profile = MutableStateFlow<UserProfile?>(null)
    val profile: StateFlow<UserProfile?> = _profile.asStateFlow()

    suspend fun refresh(): Outcome<UserProfile> = outcome {
        api.me().toProfile().also { p ->
            _profile.value = p
            cache?.put(CACHE_KEY, CachedProfile.serializer(), CachedProfile(p.id, p.name, p.imageTag, p.isAdministrator, p.lastLogin))
        }
    }

    /** Shows the last known profile while Jellyfin answers (no network request). */
    suspend fun restore() {
        if (_profile.value != null) return
        val saved = cache?.get(CACHE_KEY, CachedProfile.serializer()) ?: return
        if (saved.id != session.activeSession()?.userId) return
        if (_profile.value == null) {
            _profile.value = UserProfile(saved.id, saved.name, saved.imageTag, saved.isAdministrator, saved.lastLogin)
        }
    }

    @kotlinx.serialization.Serializable
    private data class CachedProfile(
        val id: String,
        val name: String,
        val imageTag: String? = null,
        val isAdministrator: Boolean = false,
        val lastLogin: String? = null,
    )

    private companion object {
        const val CACHE_KEY = "me"
    }

    /**
     * Registers this client as an audio-only session (visible in the Jellyfin dashboard). Not
     * [controllable] (Kalena Connect off in the car): no other device lists it or controls it.
     */
    suspend fun reportCapabilities(controllable: Boolean = true) {
        try {
            api.reportCapabilities(
                if (controllable) ClientCapabilitiesDto() else ClientCapabilitiesDto(supportedCommands = emptyList(), supportsMediaControl = false),
            )
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
        }
    }

    /**
     * Jellyfin lets users change their own picture. If the server refuses, the picture is kept
     * as a local customisation on this device. Returns true when stored on the server.
     */
    suspend fun setAvatar(image: Uri): Outcome<Boolean> = outcome {
        val userId = session.activeSession()?.userId ?: throw AppException(AppError.SessionExpired)
        val jpeg = withContext(Dispatchers.IO) { PlaylistRepository.encodeJpeg(context, image, 600) }
        val body = Base64.encodeToString(jpeg, Base64.NO_WRAP).toRequestBody("image/jpeg".toMediaType())
        val response = api.uploadUserImage(userId, body)
        if (response.isSuccessful) {
            settings.update { it.copy(localAvatarPath = null) }
            refresh()
            true
        } else {
            val file = withContext(Dispatchers.IO) {
                File(context.filesDir, "avatar.jpg").apply { writeBytes(jpeg) }
            }
            settings.update { it.copy(localAvatarPath = file.absolutePath + "?v=" + System.currentTimeMillis()) }
            false
        }
    }

    suspend fun setLocalDisplayName(name: String?) {
        settings.update { it.copy(localDisplayName = name?.trim()?.takeIf { n -> n.isNotEmpty() }) }
    }

    fun clear() {
        _profile.value = null
    }
}
