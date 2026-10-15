package com.rubengb.kalena.data.lyrics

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

private val Context.geminiDataStore: DataStore<Preferences> by preferencesDataStore(name = "gemini")

/**
 * The person's free Gemini API key («Traducir letras», Rubén, 16-oct). Typed once in Ajustes →
 * Letras and kept only on this device, encrypted with a key in the Android Keystore (like the
 * Jellyfin session): never in the repository, the build or the published APK, and never logged.
 * Also remembers the day whose free requests ran out, so nothing more is sent until the next one.
 */
class GeminiKeyStore(context: Context, private val cipher: SecretCipher) {
    private val dataStore = context.applicationContext.geminiDataStore

    val configured: Flow<Boolean> = dataStore.data.map { it[KEY] != null }

    /** The day (yyyy-MM-dd) whose free requests ran out, if any. */
    val exhaustedDay: Flow<String?> = dataStore.data.map { it[EXHAUSTED] }

    suspend fun key(): String? =
        dataStore.data.map { prefs -> prefs[KEY]?.let { runCatching { cipher.decrypt(it) }.getOrNull() } }.flowOn(Dispatchers.IO).first()

    suspend fun save(key: String) {
        val encrypted = cipher.encrypt(key.trim())
        dataStore.edit {
            it[KEY] = encrypted
            it.remove(EXHAUSTED)
            it.remove(INVALID)
        }
    }

    suspend fun clear() {
        dataStore.edit {
            it.remove(KEY)
            it.remove(EXHAUSTED)
            it.remove(INVALID)
        }
    }

    suspend fun markExhausted(day: String) {
        dataStore.edit { it[EXHAUSTED] = day }
    }

    /** Google refused the key (wrong or revoked): nothing is sent until another one is saved. */
    val invalid: Flow<Boolean> = dataStore.data.map { it[INVALID] == true }

    suspend fun markInvalid() {
        dataStore.edit { it[INVALID] = true }
    }

    private companion object {
        val KEY = stringPreferencesKey("api_key")
        val EXHAUSTED = stringPreferencesKey("exhausted_day")
        val INVALID = booleanPreferencesKey("invalid")
    }
}
