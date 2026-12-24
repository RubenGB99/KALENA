package com.rubengb.kalena.ui.library

import android.content.Context
import android.content.SharedPreferences

/**
 * The order chosen in the Library, kept until changed (Jorge, 11-nov: «que se quede donde lo
 * pongo», it went back to «Recientes»): Galaxy's per tab and Material's one order.
 */
object LibraryOrderStore {
    @Volatile
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        prefs = context.getSharedPreferences("library_order", Context.MODE_PRIVATE)
    }

    fun get(key: String): String? = runCatching { prefs?.getString(key, null) }.getOrNull()

    fun put(key: String, value: String) {
        runCatching { prefs?.edit()?.putString(key, value)?.apply() }
    }

    /** When each album or artist was last put from here (Jellyfin says it only of songs): «Recientes» of «Todo». */
    private val _heard = kotlinx.coroutines.flow.MutableStateFlow<Map<String, Long>?>(null)
    val heard: Map<String, Long> get() = _heard.value ?: get("heard").orEmpty().split(';').mapNotNull { p -> p.split('=').takeIf { it.size == 2 }?.let { (id, at) -> at.toLongOrNull()?.let { id to it } } }.toMap().also { _heard.value = it }
    val heardFlow: kotlinx.coroutines.flow.StateFlow<Map<String, Long>?> get() = _heard

    /** Another account may come: what was heard here is of this one. */
    fun forgetHeard() { _heard.value = emptyMap(); put("heard", "") }

    fun markHeard(id: String) {
        val next = (heard + (id to System.currentTimeMillis())).entries.sortedByDescending { it.value }.take(100).associate { it.key to it.value }
        _heard.value = next
        put("heard", next.entries.joinToString(";") { "${it.key}=${it.value}" })
    }

    inline fun <reified E : Enum<E>> read(key: String, default: E): E =
        get(key)?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: default
}
