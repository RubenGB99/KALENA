package com.rubengb.sonora.data.repository

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.rubengb.sonora.core.AppError
import com.rubengb.sonora.core.AppException
import com.rubengb.sonora.core.Outcome
import com.rubengb.sonora.core.outcome
import com.rubengb.sonora.data.jellyfin.JellyfinApi
import com.rubengb.sonora.data.jellyfin.dto.ClientCapabilitiesDto
import com.rubengb.sonora.data.session.SessionManager
import com.rubengb.sonora.data.settings.SettingsRepository
import com.rubengb.sonora.domain.mapper.toProfile
import com.rubengb.sonora.domain.model.UserProfile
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
) {
    private val _profile = MutableStateFlow<UserProfile?>(null)
    val profile: StateFlow<UserProfile?> = _profile.asStateFlow()

    suspend fun refresh(): Outcome<UserProfile> = outcome {
        api.me().toProfile().also { _profile.value = it }
    }

    /** Registers this client as an audio-only session (visible in the Jellyfin dashboard). */
    suspend fun reportCapabilities() {
        try {
            api.reportCapabilities(ClientCapabilitiesDto())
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
