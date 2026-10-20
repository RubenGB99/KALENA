package com.rubengb.kalena.data.jellyfin

/** Type-safe builder for the many optional query parameters of `GET /Items` and friends. */
class ItemQuery(userId: String) {
    private val params = linkedMapOf("userId" to userId)

    fun types(vararg kinds: String) = apply { params["includeItemTypes"] = kinds.joinToString(",") }
    fun recursive(value: Boolean = true) = apply { params["recursive"] = value.toString() }
    fun sort(vararg by: String, descending: Boolean = false) = apply {
        params["sortBy"] = by.joinToString(",")
        params["sortOrder"] = if (descending) "Descending" else "Ascending"
    }
    fun fields(vararg f: String) = apply { if (f.isNotEmpty()) params["fields"] = f.joinToString(",") }
    /** Several sorts, each with its own direction (true: descending). */
    fun sortEach(vararg by: Pair<String, Boolean>) = apply {
        params["sortBy"] = by.joinToString(",") { it.first }
        params["sortOrder"] = by.joinToString(",") { if (it.second) "Descending" else "Ascending" }
    }
    fun page(startIndex: Int, limit: Int) = apply {
        params["startIndex"] = startIndex.toString()
        params["limit"] = limit.toString()
    }
    fun limit(limit: Int) = apply { params["limit"] = limit.toString() }
    fun parent(id: String) = apply { params["parentId"] = id }
    fun artistIds(vararg ids: String) = apply { params["artistIds"] = ids.joinToString(",") }
    fun albumArtistIds(vararg ids: String) = apply { params["albumArtistIds"] = ids.joinToString(",") }
    fun albumIds(vararg ids: String) = apply { params["albumIds"] = ids.joinToString(",") }
    /** Jellyfin binds `genreIds` as a pipe-delimited list (OR). */
    fun genreIds(vararg ids: String) = apply { params["genreIds"] = ids.joinToString("|") }
    fun ids(ids: Collection<String>) = apply { params["ids"] = ids.joinToString(",") }
    fun years(vararg years: Int) = apply { params["years"] = years.joinToString(",") }
    fun favoritesOnly() = apply { params["isFavorite"] = "true" }
    fun filters(vararg f: String) = apply { params["filters"] = f.joinToString(",") }
    fun search(term: String) = apply { params["searchTerm"] = term }
    fun mediaTypes(vararg t: String) = apply { params["mediaTypes"] = t.joinToString(",") }
    fun totalCount(enabled: Boolean) = apply { params["enableTotalRecordCount"] = enabled.toString() }
    /** «Thumb» too: an album's «Miniatura» is its still cover (see [com.rubengb.kalena.domain.model.ArtworkRef.stillTag]). */
    fun images(types: List<String> = listOf("Primary", "Backdrop", "Thumb")) = apply {
        params["imageTypeLimit"] = "1"
        params["enableImageTypes"] = types.joinToString(",")
    }
    fun userData(enabled: Boolean = true) = apply { params["enableUserData"] = enabled.toString() }
    fun set(key: String, value: String) = apply { params[key] = value }

    fun build(): Map<String, String> = params.toMap()

    companion object {
        // BaseItemKind
        const val AUDIO = "Audio"
        const val MUSIC_ALBUM = "MusicAlbum"
        const val MUSIC_ARTIST = "MusicArtist"
        const val PLAYLIST = "Playlist"

        // ItemSortBy
        const val SORT_NAME = "SortName"
        /**
         * The title itself, compared the way people read it (accents and case ignored). For songs
         * use this, not [SORT_NAME]: Jellyfin builds a song's SortName as «disc - track - title»
         * («0001 - 0002 - Árbol»), so «by title» came out grouped by track number, and songs with
         * a disc number (most .m4a) apart from those without (many FLAC).
         */
        const val NAME = "Name"
        const val ALBUM = "Album"
        const val ALBUM_ARTIST = "AlbumArtist"
        const val ARTIST = "Artist"
        const val DATE_CREATED = "DateCreated"
        const val DATE_PLAYED = "DatePlayed"
        const val PLAY_COUNT = "PlayCount"
        const val PRODUCTION_YEAR = "ProductionYear"
        const val PREMIERE_DATE = "PremiereDate"
        const val RANDOM = "Random"
        const val RUNTIME = "Runtime"
        const val PARENT_INDEX = "ParentIndexNumber"
        const val INDEX = "IndexNumber"

        // ItemFields that are not part of the default DTO
        const val F_DATE_CREATED = "DateCreated"
        const val F_MEDIA_SOURCES = "MediaSources"
        const val F_OVERVIEW = "Overview"
        const val F_CHILD_COUNT = "ChildCount"
        const val F_CUMULATIVE_RUNTIME = "CumulativeRunTimeTicks"
        const val F_SORT_NAME = "SortName"
        const val F_CAN_DELETE = "CanDelete"
        const val F_GENRES = "Genres"

        /** Fields every song list needs (lightweight; media sources are fetched on demand). */
        val SONG_FIELDS = arrayOf(F_DATE_CREATED)
    }
}
