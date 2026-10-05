package com.rubengb.kalena.data.recognition

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.rubengb.kalena.data.session.SecretCipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

private val Context.auddDataStore: DataStore<Preferences> by preferencesDataStore(name = "audd")

/**
 * The AudD api_token for the test phase. It is typed once in "Identificar canción" and kept
 * only on this device, encrypted with a key in the Android Keystore (like the Jellyfin
 * session): it is never in the repository, the build or the published APK, and never logged.
 * Also remembers when the requests have run out, so nothing more is sent until the token changes.
 */
class AuddTokenStore(context: Context, private val cipher: SecretCipher) {

    private val dataStore = context.applicationContext.auddDataStore

    /** Whether a token is saved (the token itself is only read when a request is sent). */
    val configured: Flow<Boolean> = dataStore.data.map { it[TOKEN] != null }

    val quotaExhausted: Flow<Boolean> = dataStore.data.map { it[QUOTA_EXHAUSTED] == true }

    suspend fun token(): String? =
        dataStore.data.map { prefs -> prefs[TOKEN]?.let { cipher.decrypt(it) } }.flowOn(Dispatchers.IO).first()

    suspend fun isQuotaExhausted(): Boolean = quotaExhausted.first()

    /** Saves a new token (and forgets that the previous one had run out). */
    suspend fun save(token: String) {
        val encrypted = cipher.encrypt(token.trim())
        dataStore.edit {
            it[TOKEN] = encrypted
            it.remove(QUOTA_EXHAUSTED)
        }
    }

    suspend fun clear() {
        dataStore.edit {
            it.remove(TOKEN)
            it.remove(QUOTA_EXHAUSTED)
        }
    }

    suspend fun markQuotaExhausted() {
        dataStore.edit { it[QUOTA_EXHAUSTED] = true }
    }

    private companion object {
        val TOKEN = stringPreferencesKey("api_token")
        val QUOTA_EXHAUSTED = booleanPreferencesKey("quota_exhausted")
    }
}
