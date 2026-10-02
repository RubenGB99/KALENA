package com.rubengb.kalena.data.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * In-memory overlay of favourite states. Updated optimistically when the user toggles a
 * favourite and by Jellyfin `UserDataChanged` WebSocket events (e.g. a change made from the web
 * UI), so every screen reflects the change immediately without refetching.
 */
class FavoritesStore {
    private val _overrides = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val overrides: StateFlow<Map<String, Boolean>> = _overrides.asStateFlow()

    fun set(itemId: String, favorite: Boolean) {
        _overrides.update { it + (itemId to favorite) }
    }

    fun setAll(values: Map<String, Boolean>) {
        if (values.isNotEmpty()) _overrides.update { it + values }
    }

    fun isFavorite(itemId: String, fallback: Boolean): Boolean = _overrides.value[itemId] ?: fallback

    fun clear() {
        _overrides.value = emptyMap()
    }
}
