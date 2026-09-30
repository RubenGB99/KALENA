package com.rubengb.sonora.data.session

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

private val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore(name = "session")

/** The persisted session. The password is never stored; only the access token (encrypted). */
data class StoredSession(
    val serverId: String,
    val serverName: String?,
    val userId: String,
    val userName: String,
    val lanUrl: String?,
    val wanUrl: String?,
    /** Decrypted token, null when it has been invalidated (expired/revoked). */
    val token: String?,
)

class SessionStore(context: Context, private val cipher: SecretCipher) {

    private val dataStore = context.applicationContext.sessionDataStore

    val session: Flow<StoredSession?> = dataStore.data.map { prefs ->
        val serverId = prefs[SERVER_ID] ?: return@map null
        val userId = prefs[USER_ID] ?: return@map null
        StoredSession(
            serverId = serverId,
            serverName = prefs[SERVER_NAME],
            userId = userId,
            userName = prefs[USER_NAME].orEmpty(),
            lanUrl = prefs[LAN_URL],
            wanUrl = prefs[WAN_URL],
            token = prefs[TOKEN]?.let { cipher.decrypt(it) },
        )
    }.flowOn(Dispatchers.IO)

    suspend fun current(): StoredSession? = session.first()

    suspend fun save(session: StoredSession) {
        val encrypted = session.token?.let { cipher.encrypt(it) }
        dataStore.edit { prefs ->
            prefs[SERVER_ID] = session.serverId
            prefs[USER_ID] = session.userId
            prefs[USER_NAME] = session.userName
            session.serverName?.let { prefs[SERVER_NAME] = it } ?: prefs.remove(SERVER_NAME)
            session.lanUrl?.let { prefs[LAN_URL] = it } ?: prefs.remove(LAN_URL)
            session.wanUrl?.let { prefs[WAN_URL] = it } ?: prefs.remove(WAN_URL)
            if (encrypted != null) prefs[TOKEN] = encrypted else prefs.remove(TOKEN)
        }
    }

    suspend fun updateEndpoints(lanUrl: String?, wanUrl: String?) {
        dataStore.edit { prefs ->
            lanUrl?.let { prefs[LAN_URL] = it } ?: prefs.remove(LAN_URL)
            wanUrl?.let { prefs[WAN_URL] = it } ?: prefs.remove(WAN_URL)
        }
    }

    suspend fun invalidateToken() {
        dataStore.edit { it.remove(TOKEN) }
    }

    suspend fun clear() {
        dataStore.edit { it.clear() }
    }

    private companion object {
        val SERVER_ID = stringPreferencesKey("server_id")
        val SERVER_NAME = stringPreferencesKey("server_name")
        val USER_ID = stringPreferencesKey("user_id")
        val USER_NAME = stringPreferencesKey("user_name")
        val LAN_URL = stringPreferencesKey("lan_url")
        val WAN_URL = stringPreferencesKey("wan_url")
        val TOKEN = stringPreferencesKey("token_enc")
    }
}
