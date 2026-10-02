package com.rubengb.kalena.data.jellyfin

import kotlinx.serialization.json.Json

object JellyfinJson {
    val instance: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
        isLenient = true
        encodeDefaults = true
    }
}
