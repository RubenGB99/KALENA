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

    inline fun <reified E : Enum<E>> read(key: String, default: E): E =
        get(key)?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: default
}
