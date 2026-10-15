package com.rubengb.kalena.live

import com.rubengb.kalena.data.jellyfin.ItemQuery
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.jellyfin.JellyfinJson
import com.rubengb.kalena.data.jellyfin.dto.BaseItemDto
import com.rubengb.kalena.domain.mapper.toAlbum
import com.rubengb.kalena.domain.mapper.toArtist
import com.rubengb.kalena.domain.mapper.toSong
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assume.assumeTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.File
import java.text.Normalizer
import java.util.concurrent.TimeUnit

/**
 * Read-only diagnosis against Rubén's real Jellyfin (only in the «Diagnóstico de un artista»
 * workflow, skipped everywhere else): the same requests and parsing as Kalena's artist page, for
 * the cards named like [WANTED]. Writes only steps, counts, HTTP codes and error kinds; never
 * titles or names (Rubén: nothing of the library in public logs).
 */
class LiveArtistDiagTest {
    private val out = StringBuilder()
    private fun say(line: String) { out.appendLine(line) }

    @Test
    fun artistPage() = runBlocking {
        val url = System.getenv("JELLYFIN_URL")?.trimEnd('/')
        val key = System.getenv("JELLYFIN_API_KEY")
        assumeTrue(!url.isNullOrBlank() && !key.isNullOrBlank())
        val auth = "MediaBrowser Client=\"Kalena-diag\", Device=\"ci\", DeviceId=\"kalena-diag\", Version=\"1\", Token=\"$key\""
        val client = OkHttpClient.Builder()
            .addInterceptor { it.proceed(it.request().newBuilder().header("Authorization", auth).build()) }
            .readTimeout(120, TimeUnit.SECONDS)
            .build()
        val api = Retrofit.Builder().baseUrl("$url/").client(client)
            .addConverterFactory(JellyfinJson.instance.asConverterFactory("application/json".toMediaType()))
            .build().create(JellyfinApi::class.java)
        try {
            say("Versión de Jellyfin: ${api.publicInfo().version}")
            val users = client.newCall(Request.Builder().url("$url/Users").build()).execute().use { r ->
                JellyfinJson.instance.parseToJsonElement(r.body!!.string()).jsonArray.map { u ->
                    val o = u.jsonObject
                    o["Id"]!!.jsonPrimitive.content to (o["Policy"]?.jsonObject?.get("IsAdministrator")?.jsonPrimitive?.content == "true")
                }
            }
            users.forEachIndexed { i, (uid, admin) ->
                say("\n## Usuario ${i + 1}${if (admin) " (administrador)" else ""}")
                user(api, uid)
            }
        } catch (e: Exception) {
            say("Error general: ${kind(e)}")
        }
        val file = System.getenv("DIAG_OUT") ?: "build/diag-artista.md"
        File(file).writeText(out.toString())
    }

    private suspend fun user(api: JellyfinApi, uid: String) {
        fun q() = ItemQuery(uid)
        val cards = LinkedHashMap<String, BaseItemDto>()
        step("buscar fichas (Items)") {
            api.items(q().types(ItemQuery.MUSIC_ARTIST).recursive().search("Lola").limit(100).build()).items
                .filter { it.name.matches() }.onEach { cards[it.id] = it }.size
        }
        step("buscar fichas (Artists)") {
            api.artists(q().search("Lola").limit(100).build()).items.filter { it.name.matches() }.onEach { cards[it.id] = it }.size
        }
        step("buscar fichas (AlbumArtists)") {
            api.albumArtists(q().search("Lola").limit(100).build()).items.filter { it.name.matches() }.onEach { cards[it.id] = it }.size
        }
        // Songs that name them, to see the cards songs lead to (what Kalena opens from a song).
        step("artistas de sus canciones") {
            var n = 0
            var noId = 0
            api.items(q().types(ItemQuery.AUDIO).recursive().set("artists", "$WANTED|Lola Indigo").fields(*ItemQuery.SONG_FIELDS).limit(500).build()).items.forEach { s ->
                (s.artistItems.orEmpty() + s.albumArtists.orEmpty()).forEach { a ->
                    if (a.name.matches()) {
                        n++
                        val aid = a.id
                        if (aid == null) noId++ else if (aid !in cards) cards[aid] = BaseItemDto(id = aid, name = a.name)
                    }
                }
            }
            if (noId > 0) say("- artistas de canciones sin id: $noId")
            n
        }
        say("Fichas distintas: ${cards.size}")
        cards.values.forEachIndexed { i, card ->
            val name = card.name.orEmpty()
            val flags = listOf(
                if (name.any { it in "ÍíÉéÁáÓóÚú" }) "con tilde" else "sin tilde",
                if (name.any { it in ",;/|&" }) "con varios nombres" else "un nombre",
                if (name != name.trim()) "espacios de más" else null,
            ).filterNotNull().joinToString(", ")
            say("\n### Ficha ${i + 1} ($flags)")
            val id = card.id
            step("abrir la ficha") { api.item(id, uid).toArtist(); 1 }
            step("Canciones (más escuchadas)") {
                api.items(songQuery(q()).artistIds(id).sort(ItemQuery.PLAY_COUNT, ItemQuery.NAME, descending = true).limit(20).build()).items.map { it.toSong() }.size
            }
            step("última canción") { api.items(songQuery(q()).artistIds(id).sort(ItemQuery.DATE_CREATED, descending = true).limit(1).build()).items.map { it.toSong() }.size }
            step("último álbum") {
                api.items(q().albumArtistIds(id).types(ItemQuery.MUSIC_ALBUM).recursive().sort(ItemQuery.DATE_CREATED, descending = true)
                    .fields(ItemQuery.F_DATE_CREATED).limit(20).images().build()).items.map { it.toAlbum() }.size
            }
            step("álbumes propios") {
                api.items(q().albumArtistIds(id).types(ItemQuery.MUSIC_ALBUM).recursive().sort(ItemQuery.PRODUCTION_YEAR, ItemQuery.SORT_NAME, descending = true)
                    .fields(ItemQuery.F_CHILD_COUNT, ItemQuery.F_CUMULATIVE_RUNTIME).limit(300).images().build()).items.map { it.toAlbum() }.size
            }
            step("aparece en") {
                api.items(q().set("contributingArtistIds", id).types(ItemQuery.MUSIC_ALBUM).recursive()
                    .sort(ItemQuery.PRODUCTION_YEAR, ItemQuery.SORT_NAME, descending = true).limit(30).images().build()).items.map { it.toAlbum() }.size
            }
            step("similares") { api.similar(id, q().limit(12).images().build()).items.map { it.toArtist() }.size }
            step("nombre por Items?ids") { api.items(q().ids(listOf(id)).build()).items.size }
        }
    }

    private fun songQuery(q: ItemQuery) = q.types(ItemQuery.AUDIO).recursive().fields(*ItemQuery.SONG_FIELDS).images()

    private suspend fun step(label: String, block: suspend () -> Int) {
        val line = try {
            "OK (${block()})"
        } catch (e: Exception) {
            "FALLA: ${kind(e)}"
        }
        say("- $label: $line")
    }

    /** The kind of error only: HTTP code, or the JSON path that could not be read (never its value). */
    private fun kind(e: Throwable): String = when (e) {
        is HttpException -> "HTTP ${e.code()}"
        else -> {
            val path = Regex("""at path: (\S+)""").find(e.message.orEmpty())?.groupValues?.get(1)
            val field = Regex("""[Ff]ield '([A-Za-z]+)'""").find(e.message.orEmpty())?.groupValues?.get(1)
            listOfNotNull(e::class.simpleName, path?.let { "en $it" }, field?.let { "campo $it" }).joinToString(" ")
        }
    }

    private fun String?.matches(): Boolean {
        val plain = Normalizer.normalize(this.orEmpty(), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()
        return "lola indigo" in plain
    }

    private companion object {
        const val WANTED = "Lola Índigo"
    }
}
