package com.rubengb.kalena.desktop.ui.pc

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.Route
import com.rubengb.kalena.desktop.data.Album
import com.rubengb.kalena.desktop.data.Art
import com.rubengb.kalena.desktop.data.ForYou
import com.rubengb.kalena.desktop.data.Listens
import com.rubengb.kalena.desktop.data.ThisDay
import com.rubengb.kalena.desktop.data.Artist
import com.rubengb.kalena.desktop.data.PlayContext
import com.rubengb.kalena.desktop.data.Playlist
import com.rubengb.kalena.desktop.data.Radio
import com.rubengb.kalena.desktop.data.Song
import com.rubengb.kalena.desktop.ui.failureText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.random.Random

/** Something to play or open from Inicio. */
sealed interface Pick {
    val title: String
    val art: Art?

    data class OfPlaylist(val p: Playlist) : Pick { override val title get() = p.name; override val art get() = p.art }
    data class OfAlbum(val id: String, override val title: String, override val art: Art?) : Pick
}

/** A mix of «Hecho para ti»: made when it is played, so it is never the same. */
data class Mix(val title: String, val text: String, val art: Art?, val round: Boolean = false, val songs: suspend () -> List<Song>)

data class HomeData(
    val quick: List<Pick>, val mixes: List<Mix>, val albums: List<Album>, val essentials: List<Mix>, val radios: List<Mix>, val week: List<Song>, val forgotten: List<Song>, val thisDay: ThisDay?,
)

/** The menu of the right button: where, over which songs and what list they are in. */
data class MenuAt(val at: Offset, val songs: List<Song>, val table: TableActions?)

/** What the keys and the menu can do with the list open (set by the table that shows). */
interface TableActions {
    val chosen: List<Song>
    fun selectAll()
    fun clear()
    fun move(by: Int, extend: Boolean)
    fun playChosen()
    /** Takes the chosen songs out of the list (a playlist's); null: the list does not let. */
    val remove: ((List<Song>) -> Unit)?
    val removeLabel: String get() = "Quitar de la playlist"
}

/**
 * What Material's window for a PC (29-dic) keeps while Kalena is open: the library's songs, the
 * playlists of the side menu, Inicio, the pages already read (going back shows them at once, where
 * they were) and what is open over the window (the search, a menu, «Información»).
 */
class PcState(private val app: AppState) {
    var songs by mutableStateOf<List<Song>?>(null); private set
    var songsLoading by mutableStateOf(false); private set
    var playlists by mutableStateOf<List<Playlist>?>(null); private set
    var home by mutableStateOf<HomeData?>(null); private set
    var homeProblem by mutableStateOf<String?>(null); private set
    /** Favourites changed here, over what Jellyfin said when each list was read. */
    private val favourites = mutableStateMapOf<String, Boolean>()

    /** The picture of an album or an artist on its way to its page, or back. */
    internal val flights = Flights(app)
    /** Apple Music's wide picture of an artist, if it is here already. */
    internal fun bandOf(id: String): androidx.compose.ui.graphics.ImageBitmap? = if (!app.prefs.applePictures) null else wideOf(app.looks.peek(id))?.let { app.images.cached(art(it, 1600), 1600) }

    var searching by mutableStateOf(false)
    var menu by mutableStateOf<MenuAt?>(null)
    var info by mutableStateOf<Song?>(null)
    /** «Nueva playlist» is asked, with these songs in it (empty: none yet). */
    var newPlaylist by mutableStateOf<List<Song>?>(null)
    var table: TableActions? = null
    /** «Atajos de teclado» is open (F1). */
    /** The heads' menu: where, and the columns that page does not have. */
    var columnsAt by mutableStateOf<Pair<Offset, Set<Col>>?>(null)
    /** Ajustes → «Ventana» is open (a page only this window has). */
    /** Ajustes' pages of this window's own: «VENTANA», «INICIO» or none. */
    var ownPage by mutableStateOf("")
    var windowPage: Boolean
        get() = ownPage == "VENTANA"
        set(v) { ownPage = if (v) "VENTANA" else "" }
    var keysShown by mutableStateOf(false)
    /** An album whose songs are not alike: the quality of each («Calidad mixta»). */
    var mixed by mutableStateOf<List<Song>?>(null)
    /** The files of the songs asked for ([askFiles]): Dolby Atmos, Hi-Res, their resolution… */
    val files = androidx.compose.runtime.mutableStateMapOf<String, com.rubengb.kalena.desktop.data.SongFile>()
    private val filesAsked = HashSet<String>()
    var filesProblem by mutableStateOf(false)
        private set

    /** Reads the files of [songs] not known yet; without connection they are asked for again the next time. */
    fun askFiles(songs: List<Song>) {
        val ids = songs.map { it.id }.filter { it !in files && !com.rubengb.kalena.desktop.data.Radio.isRadio(it) && filesAsked.add(it) }
        if (ids.isEmpty()) return
        app.scope.launch {
            try { val got = app.jellyfin.files(ids); if (ids.first() in filesAsked) { filesProblem = false; ids.forEach { files[it] = got[it] ?: com.rubengb.kalena.desktop.data.SongFile(null, null, null, emptyList()) } } }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { filesAsked.removeAll(ids.toSet()); filesProblem = true }
        }
    }
    /** Songs carried by the mouse, and where each playlist of the menu is to leave them on it. */
    internal var carry by mutableStateOf<Carry?>(null)
    internal val shelves = HashMap<String, androidx.compose.ui.geometry.Rect>()
    /** Where the player's cover is: it grows from there to the whole window, and comes back. */
    internal var coverAt: androidx.compose.ui.geometry.Rect? = null
    /** 0: the window; 1: the player over all of it. */
    internal val full = androidx.compose.animation.core.Animatable(0f)
    /** Asks the list open to put the writing in its filter (Ctrl+F). */
    var filterAsked by mutableStateOf(0)
    /** A list's filter is being written in: the keys that touch the list are not for it. */
    var writing = false
    var songsProblem by mutableStateOf<String?>(null); private set
    /** Playlists changed from elsewhere in the window: the page open reads them again. */
    val changes = mutableStateMapOf<String, Int>()

    /** The library's names for Buscar, made again when the songs are read again. */
    private var names: Pair<Any, com.rubengb.kalena.desktop.data.Names>? = null

    /** What [term] finds: the library's names, which forgive mistakes, at once ([first]), and then with Jellyfin's. */
    suspend fun search(term: String, first: (com.rubengb.kalena.desktop.data.SearchResults) -> Unit = {}): com.rubengb.kalena.desktop.data.SearchResults {
        val all = songs
        if (!all.isNullOrEmpty()) first(joined(term, all, com.rubengb.kalena.desktop.data.SearchResults()))
        val server = try { app.jellyfin.search(term) } catch (e: CancellationException) { throw e } catch (e: Exception) { if (all.isNullOrEmpty()) throw e else com.rubengb.kalena.desktop.data.SearchResults() }
        return if (all.isNullOrEmpty()) server else joined(term, all, server)
    }

    private suspend fun joined(term: String, all: List<Song>, server: com.rubengb.kalena.desktop.data.SearchResults): com.rubengb.kalena.desktop.data.SearchResults {
        val lists = playlists.orEmpty()
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val n = names?.takeIf { it.first === all }?.second ?: com.rubengb.kalena.desktop.data.Names(all, page<List<Artist>>("artists").orEmpty()).also { names = all to it }
            n.find(term, server, lists)
        }
    }

    /** The search opens: the names and the artists' photos are made ready while the user writes. */
    fun warmSearch() {
        loadSongs()
        if (page<List<Artist>>("artists") == null && artistsJob?.isActive != true) artistsJob = app.scope.launch {
            runCatching { readArtists() }.onSuccess { keep("artists", it); names = null }.onFailure { if (it is CancellationException) throw it }
        }
    }

    suspend fun readArtists(): List<Artist> {
        val l = ArrayList<Artist>()
        while (true) { val part = app.jellyfin.artists(l.size, 500); val had = l.size; l += part.filter { a -> l.none { it.id == a.id } }; if (part.size < 500 || l.size == had) break }
        return l.toList()
    }

    private val kept = LinkedHashMap<String, Any>()
    private var songsAt = 0L
    private var homeAt = 0L
    private var songsJob: Job? = null
    private var homeJob: Job? = null
    private var listsJob: Job? = null
    private var artistsJob: Job? = null

    /** What page [key] showed last (the newest 40 are kept). */
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> page(key: String): T? = kept[key] as T?
    fun keep(key: String, value: Any) { kept.remove(key); kept[key] = value; while (kept.size > 40) kept.remove(kept.keys.first()) }

    fun forget() {
        songsJob?.cancel(); homeJob?.cancel(); app.looks.forget(); listsJob?.cancel(); artistsJob?.cancel(); changes.clear(); songsProblem = null
        songs = null; names = null; playlists = null; home = null; homeProblem = null; favourites.clear(); kept.clear()
        flights.clear(); seed = System.nanoTime(); songsAt = 0; homeAt = 0; searching = false; menu = null; carry = null; columnsAt = null; keysShown = false; mixed = null; files.clear(); filesAsked.clear(); shelves.clear(); info = null; newPlaylist = null; songsLoading = false
    }

    /** The library's songs, read in parts; read again quietly if they are more than five minutes old. */
    fun loadSongs() {
        if (songsJob?.isActive == true || (songs != null && System.currentTimeMillis() - songsAt < 300_000)) return
        songsJob = app.scope.launch {
            songsLoading = true
            songsProblem = null
            try {
                val all = ArrayList<Song>()
                val seen = HashSet<String>()
                while (true) {
                    val part = app.jellyfin.songsPart(all.size, PART)
                    val fresh = part.filter { seen.add(it.id) }
                    all += fresh
                    // The first time they show as they come; later, all at once.
                    if (songsAt == 0L) songs = all.toList()
                    // (A server that gives the same songs again has no more.)
                    if (part.size < PART || fresh.isEmpty()) break
                }
                songs = all
                songsAt = System.currentTimeMillis()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val why = failureText(e, "No se han podido cargar las canciones.")
                if (songs.isNullOrEmpty()) { songs = null; songsProblem = why } else why?.let(app::say)
            } finally {
                songsLoading = false
            }
        }
    }

    fun loadPlaylists() {
        listsJob?.cancel()
        listsJob = app.scope.launch {
            app.syncPlaylistOrder()
            runCatching { app.jellyfin.playlists() }.onSuccess { l ->
                l.forEach { p -> p.art?.let { app.playlistArt[p.id] = it } }
                playlists = l
            }.onFailure { if (it is CancellationException) throw it }
        }
    }

    fun loadHome() {
        if (homeJob?.isActive == true || (home != null && System.currentTimeMillis() - homeAt < 600_000)) return
        homeJob = app.scope.launch {
            homeProblem = null
            try {
                val here = coroutineContext[kotlin.coroutines.ContinuationInterceptor]!!
                // (Counted apart: with much music it is not little.) The first time, what is there already is shown while the rest comes.
                home = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { readHome(if (home != null) null else ({ h -> kotlinx.coroutines.withContext(here) { home = h } })) }
                homeAt = System.currentTimeMillis()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (home == null) homeProblem = failureText(e, "No se ha podido cargar Inicio.")
            }
        }
    }

    /** What is drawn by lot stays the same while Kalena is open: Inicio read again does not change under the mouse. */
    private var seed = System.nanoTime()

    /** Everything of Inicio; [early]: what there is of it, if the listening of the other devices takes long. */
    private suspend fun readHome(early: (suspend (HomeData) -> Unit)?): HomeData = coroutineScope {
        val j = app.jellyfin
        val zone = ZoneId.systemDefault(); val today = LocalDate.now(zone); val now = Instant.now(); val month = YearMonth.from(today)
        // What only fills a section never leaves Inicio without the others.
        fun <T> some(read: suspend () -> List<T>) = async { runCatching { read() }.getOrElse { if (it is CancellationException) throw it; emptyList() } }
        val recent = async { j.songsBy("DatePlayed", 200, played = true) }
        val most = async { j.songsBy("PlayCount", 300, played = true) }
        val unheard = some { j.songsBy("Random", 200, played = false) }
        val fresh = async { j.newAlbums(80) }
        val any = some { j.someAlbums(60) }
        val lists = some { j.playlists() }
        val loved = some { j.songsOf(favorites = true, limit = 20) }
        val listens = some { Listens(j).of(listOf(month, month.minusMonths(1)) + (Listens.FIRST_YEAR until today.year).map { YearMonth.of(it, month.month) }.filter { it.isBefore(month.minusMonths(1)) }) }
        val heard = recent.await(); val top = most.await()
        val rnd = Random(seed)
        val ranked = ForYou.artists(top)
        val covers = HashMap<String, MutableList<Song>>(); top.filter { it.art != null }.forEach { s -> s.artistIds.forEach { covers.getOrPut(it) { ArrayList() } += s } }
        // The same cover does not stand for two mixes in a row while there is another.
        val used = HashSet<Art>()
        fun cover(from: List<Song>): Art? = (from.firstOrNull { it.art != null && it.art !in used } ?: from.firstOrNull { it.art != null })?.art?.also { used += it }

        val order = app.playlistOrder.lastPlayed
        val quickLists = lists.await().sortedByDescending { order[it.id] ?: 0L }.take(4).map(Pick::OfPlaylist)
        val quickAlbums = heard.filter { it.albumId != null }.distinctBy { it.albumId }.map { Pick.OfAlbum(it.albumId!!, it.album ?: it.title, it.art) }
        // Playlists and albums in turns; what one lacks, the other fills.
        val quick = ArrayList<Pick>()
        for (i in 0 until 8) { quickLists.getOrNull(i)?.let(quick::add); quickAlbums.getOrNull(i)?.let(quick::add) }

        val mixes = ArrayList<Mix>()
        val new = ForYou.discover(unheard.await(), ranked, rnd)
        if (new.size >= 10) mixes += Mix("Descubre", "${new.size} canciones sin escuchar, según tu estilo", cover(new)) { new }
        ForYou.groups(ranked, rnd).forEach { g ->
            val ids = g.map { it.id }
            mixes += Mix("Mezcla de ${g.first().name}", ForYou.groupText(g), cover(ids.flatMap { covers[it].orEmpty() })) {
                // Half theirs, half music like theirs.
                val theirs = j.songsOf(artists = ids); val like = runCatching { j.instantMix(ids.first()) }.getOrDefault(emptyList()).filter { s -> s.artistIds.none { it in ids } }.shuffled()
                val a = theirs.take(maxOf(25, 50 - like.size)); val b = like.take(50 - a.size)
                (0 until maxOf(a.size, b.size)).flatMap { listOfNotNull(a.getOrNull(it), b.getOrNull(it)) }.distinctBy { it.id }
            }
        }
        val favourites = loved.await()
        if (favourites.isNotEmpty()) mixes += Mix("Tus favoritas al azar", "Tus canciones favoritas", cover(favourites)) { j.songsOf(favorites = true, limit = 300) }
        ForYou.decade(any.await(), rnd)?.let { (from, albums) ->
            mixes += Mix("Viaje a ${ForYou.decadeName(from)}", "Canciones de $from a ${from + 9}", albums.firstNotNullOfOrNull { it.art }) { j.songsOf(years = from..from + 9) }
        }

        val photos = runCatching { j.artistsOf(ranked.take(15).map { it.id }) }.getOrElse { if (it is CancellationException) throw it; emptyList() }.associateBy { it.id }
        fun face(r: ForYou.Ranked) = photos[r.id]?.art ?: covers[r.id]?.firstOrNull()?.art
        val essentials = ranked.take(12).shuffled(rnd).take(8).sortedByDescending { it.plays }.map { r ->
            Mix(r.name, "Esenciales", face(r), round = true) {
                val (played, never) = j.songsOf(artists = listOf(r.id), sort = "PlayCount,SortName", limit = 200).partition { it.plays > 0 }
                (played.take(30) + never.shuffled()).distinctBy { it.title.lowercase() }.take(40)
            }
        }
        val radios = (ranked.take(15).shuffled(rnd).take(4).map { r -> Mix("Radio de ${r.name}", "Artistas similares", face(r)) { j.instantMix(r.id) } } +
            (favourites + top.take(20)).distinctBy { it.id }.shuffled(rnd).take(4).map { s -> Mix("Radio de «${s.title}»", "Canciones similares", s.art) { (listOf(s) + j.instantMix(s.id)).distinctBy { it.id } } }).shuffled(rnd)

        val news = ForYou.news(fresh.await(), ranked); val forgotten = ForYou.forgotten(top, now, rnd)
        fun all(week: List<Song>, day: ThisDay?) = HomeData(quick.take(8), mixes, news, essentials, radios, week, forgotten, day)
        val plays = (if (early == null) null else withTimeoutOrNull(900) { listens.await() }) ?: run { early?.invoke(all(emptyList(), null)); listens.await() }
        val ids = ForYou.week(plays, heard, now)
        val known = (heard + top).associateBy { it.id }
        val rest = ids.filter { it !in known }.let { l -> if (l.isEmpty()) emptyMap() else runCatching { j.songsByIds(l) }.getOrElse { if (it is CancellationException) throw it; emptyList() }.associateBy { it.id } }
        val thisDay = ForYou.thisDay(plays, today, zone)?.let { (id, year) -> runCatching { ThisDay(j.album(id), year) }.getOrElse { if (it is CancellationException) throw it; null } }
        all(ids.mapNotNull { known[it] ?: rest[it] }, thisDay)
    }

    // ------------------------------------------------------------------ Órdenes

    fun isFavourite(s: Song): Boolean = favourites[s.id] ?: s.favorite

    fun favourite(list: List<Song>) {
        val real = list.filterNot { Radio.isRadio(it.id) }.ifEmpty { return }
        val on = !real.all(::isFavourite)
        real.forEach { s ->
            if (isFavourite(s) == on) return@forEach
            favourites[s.id] = on
            app.favorite(s.id, on) { favourites[s.id] = it }
        }
        app.say(if (on) (if (real.size == 1) "Añadida a favoritas" else "${real.size} canciones añadidas a favoritas") else (if (real.size == 1) "Quitada de favoritas" else "${real.size} canciones quitadas de favoritas"))
    }

    fun favouriteAlbum(a: Album) {
        val on = !(favourites[a.id] ?: a.favorite)
        favourites[a.id] = on
        app.favorite(a.id, on) { favourites[a.id] = it }
    }
    fun isFavourite(a: Album): Boolean = favourites[a.id] ?: a.favorite

    fun playNext(list: List<Song>) { app.player?.playNext(list); app.say(if (list.size == 1) "Sonará a continuación" else "${list.size} canciones sonarán a continuación") }
    fun queue(list: List<Song>) { app.player?.addToQueue(list); app.say(if (list.size == 1) "Añadida a la cola" else "${list.size} canciones añadidas a la cola") }

    fun addTo(p: Playlist, list: List<Song>) {
        app.scope.launch {
            val ok = runCatching { app.jellyfin.addToPlaylist(p.id, list.map { it.id }) }.isSuccess
            app.say(when { !ok -> "No se ha podido añadir a «${p.name}»."; list.size == 1 -> "Añadida a «${p.name}»"; else -> "${list.size} canciones añadidas a «${p.name}»" })
            if (ok) { kept.remove("playlist:${p.id}"); changes[p.id] = (changes[p.id] ?: 0) + 1; loadPlaylists() }
        }
    }

    fun create(name: String, list: List<Song>) {
        app.scope.launch {
            val ok = runCatching { app.jellyfin.createPlaylist(name, list.map { it.id }) }.isSuccess
            app.say(if (ok) "Playlist «$name» creada" else "No se ha podido crear la playlist.")
            if (ok) loadPlaylists()
        }
    }

    /** The menu's and the panel's widths while an edge is dragged; kept when it is let go. */
    var sideWidth by mutableStateOf(app.prefs.sideWidth.toFloat()); private set
    var panelWidth by mutableStateOf(app.prefs.panelWidth.toFloat()); private set
    internal fun pull(menu: Float = 0f, panel: Float = 0f) { sideWidth = (sideWidth + menu).coerceIn(180f, 340f); panelWidth = (panelWidth + panel).coerceIn(260f, 460f) }
    internal fun pulled() = app.updatePrefs { it.copy(sideWidth = sideWidth.toInt(), panelWidth = panelWidth.toInt()) }

    internal fun carryTo(at: Offset) {
        val c = carry ?: return
        c.at = at
        c.over = shelves.entries.firstOrNull { it.value.contains(at) }?.key
    }

    /** Let go: on a playlist, they go into it. */
    internal fun leave() {
        val c = carry ?: return
        carry = null
        playlists?.firstOrNull { it.id == c.over }?.let { addTo(it, c.songs) }
    }

    /** An artist's page from a song, whose list may only have the name. */
    fun openArtist(s: Song, which: Int = 0) {
        val name = s.artists.getOrNull(which) ?: return
        val id = s.artistIds.getOrNull(which)
        if (id != null) return app.open(Route.Artist(id, name))
        app.scope.launch {
            val a = runCatching { app.jellyfin.artistNamed(name) }.getOrNull()
            if (a != null) app.open(Route.Artist(a.id, a.name)) else app.say("No se ha encontrado a «$name».")
        }
    }

    fun openAlbum(s: Song) { s.albumId?.let { app.open(Route.Album(it)) } }

    /** The right button over a cover: its songs are read and the menu opens there. */
    fun menuOf(at: Offset, title: String, read: suspend () -> List<Song>) {
        app.scope.launch {
            val list = runCatching { read() }.getOrElse { if (it is CancellationException) throw it; app.say("No se ha podido leer «$title»."); return@launch }
            if (list.isEmpty()) app.say("«$title» no tiene canciones.") else menu = MenuAt(at, list, null)
        }
    }

    /** Plays what [read] gives, saying so if it cannot be read. */
    fun play(title: String, kind: PlayContext.Kind, shuffle: Boolean = false, read: suspend () -> List<Song>) {
        app.scope.launch {
            val list = runCatching { read() }.getOrElse { if (it is CancellationException) throw it; app.say("No se ha podido reproducir «$title»."); return@launch }
            if (list.isEmpty()) app.say("«$title» no tiene canciones.") else app.player?.play(list, if (shuffle) -1 else 0, PlayContext(kind, title), shuffle = shuffle)
        }
    }

    fun play(p: Playlist) { app.markPlaylistPlayed(p.id); play(p.name, PlayContext.Kind.PLAYLIST) { app.jellyfin.playlistSongs(p.id) } }
    fun playAlbum(id: String, title: String) = play(title, PlayContext.Kind.ALBUM) { app.jellyfin.albumSongs(id) }
    fun playArtist(a: Artist) = play(a.name, PlayContext.Kind.ARTIST) { app.jellyfin.artistSongs(a.id) }

    fun panel(which: String) = app.updatePrefs { it.copy(sidePanel = if (it.sidePanel == which) "" else which) }

    // ------------------------------------------------------------------ Teclado

    /**
     * A key pressed in the window that no text field took: true if it was for something. The keys a
     * Windows program has (Ctrl+K and Ctrl+F to look for, Ctrl+A, Supr, Intro, Alt+← and →, F11…).
     */
    fun key(key: Key, ctrl: Boolean, shift: Boolean, alt: Boolean): Boolean {
        if (app.updateCard && key == Key.Escape && menu == null && carry == null && columnsAt == null) { app.putUpdateAway(); return true }
        if (app.session == null) return false
        val t = table?.takeIf { !app.fullPlayer }
        val chosen = t?.chosen.orEmpty()
        when {
            key == Key.Escape -> when {
                carry != null -> carry = null
                menu != null -> menu = null
                columnsAt != null -> columnsAt = null
                keysShown -> keysShown = false
                mixed != null -> mixed = null
                searching -> searching = false
                info != null -> info = null
                newPlaylist != null -> newPlaylist = null
                app.zoomed != null -> app.zoomed = null
                app.fullPlayer -> app.fullPlayer = false
                writing -> return false
                chosen.isNotEmpty() -> t?.clear()
                else -> return false
            }
            // Something is open over the window: the rest is not for what is under it.
            columnsAt != null -> columnsAt = null
            carry != null -> return false
            app.updateCard -> return false
            key == Key.F1 -> { menu = null; searching = false; keysShown = !keysShown }
            keysShown || mixed != null || searching || info != null || newPlaylist != null || app.zoomed != null -> return false
            menu != null -> { menu = null; return key(key, ctrl, shift, alt) }
            ctrl && key == Key.K -> searching = true
            ctrl && key == Key.F -> if (app.fullPlayer) return false else filterAsked++
            writing && !alt && !(ctrl && (key == Key.L || key == Key.J)) && key != Key.F11 -> return false
            key == Key.F11 -> if (app.player?.state?.value?.current != null) app.fullPlayer = !app.fullPlayer
            key == Key.Spacebar && !ctrl && !alt -> app.player?.togglePause()
            ctrl && key == Key.DirectionRight -> app.player?.next()
            ctrl && key == Key.DirectionLeft -> app.player?.previous()
            ctrl && key == Key.DirectionUp -> volume(5)
            ctrl && key == Key.DirectionDown -> volume(-5)
            alt && key == Key.DirectionLeft -> if (app.fullPlayer) app.fullPlayer = false else app.back()
            alt && key == Key.DirectionRight -> app.forward()
            ctrl && key == Key.L -> panel("LETRA")
            ctrl && key == Key.J -> panel("COLA")
            t != null && ctrl && key == Key.A -> t.selectAll()
            t != null && !ctrl && !alt && key == Key.DirectionDown && chosen.isNotEmpty() -> t.move(1, shift)
            t != null && !ctrl && !alt && key == Key.DirectionUp && chosen.isNotEmpty() -> t.move(-1, shift)
            chosen.isEmpty() -> return app.scrollKeys(key)
            alt && (key == Key.Enter || key == Key.NumPadEnter) -> info = chosen.first()
            key == Key.Enter || key == Key.NumPadEnter -> t!!.playChosen()
            ctrl && key == Key.Q -> queue(chosen)
            ctrl && key == Key.D -> favourite(chosen)
            key == Key.Delete -> t!!.remove?.invoke(chosen) ?: return false
            else -> return app.scrollKeys(key)
        }
        return true
    }

    fun volume(by: Int) {
        val p = app.player ?: return
        val v = (p.state.value.volume + by).coerceIn(0, 100)
        p.setVolume(v)
        if (!p.controlling) app.saveVolume(v)
    }

    private companion object { const val PART = 500 }
}
