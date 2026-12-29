package com.rubengb.kalena.di

import android.app.Application
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import okio.Path.Companion.toOkioPath
import coil3.request.crossfade
import coil3.request.transitionFactory
import com.rubengb.kalena.data.cache.JsonDiskCache
import com.rubengb.kalena.data.jellyfin.DeviceIdentity
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.jellyfin.JellyfinJson
import com.rubengb.kalena.data.network.AuthInterceptor
import com.rubengb.kalena.data.network.EndpointConfig
import com.rubengb.kalena.data.network.EndpointInterceptor
import com.rubengb.kalena.data.network.EndpointManager
import com.rubengb.kalena.data.network.EndpointPolicy
import com.rubengb.kalena.data.network.HttpEndpointProber
import com.rubengb.kalena.data.network.NetworkMonitor
import com.rubengb.kalena.data.network.VirtualHost
import com.rubengb.kalena.data.repository.FavoritesStore
import com.rubengb.kalena.data.repository.LibraryRepository
import com.rubengb.kalena.data.repository.LyricsRepository
import com.rubengb.kalena.data.repository.PlaylistRepository
import com.rubengb.kalena.data.repository.UserRepository
import com.rubengb.kalena.data.session.KeystoreCipher
import com.rubengb.kalena.data.session.SessionManager
import com.rubengb.kalena.data.session.SessionState
import com.rubengb.kalena.data.session.SessionStore
import com.rubengb.kalena.data.settings.SettingsRepository
import com.rubengb.kalena.data.sync.SyncManager
import com.rubengb.kalena.player.PlayerConnection
import com.rubengb.kalena.player.PlayerFactory
import com.rubengb.kalena.player.QueuePersistence
import com.rubengb.kalena.player.StreamResolver
import com.rubengb.kalena.player.audio.PlayerSharedState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Manual dependency injection: one instance of each service for the whole process, shared by
 * the UI and the playback service. Kept explicit on purpose — the graph is small and this avoids
 * annotation processing while staying easy to follow and to replace in tests.
 */
class AppContainer(private val app: Application) {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val cacheDir: File get() = app.cacheDir
    val json: Json = JellyfinJson.instance

    val identity = DeviceIdentity(app)
    val settings = SettingsRepository(app, appScope, json)
    val fonts = com.rubengb.kalena.data.fonts.FontStore(app)
    val lyricsFonts = com.rubengb.kalena.data.fonts.LyricsFontStore(app)
    val networkMonitor = NetworkMonitor(app)

    /** Client without our interceptors: used for probing endpoints, login and external services. */
    val bareClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val prober = HttpEndpointProber(bareClient, json)
    private val sessionStore = SessionStore(app, KeystoreCipher())

    val sessionManager = SessionManager(
        scope = appScope,
        store = sessionStore,
        identity = identity,
        prober = prober,
        network = networkMonitor,
        bareClient = bareClient,
        json = json,
    )

    val endpoints = EndpointManager(
        scope = appScope,
        networkSource = networkMonitor,
        prober = prober,
        configFlow = combine(sessionManager.state, settings.settings) { state, s ->
            val stored = when (state) {
                is SessionState.Active -> state.session
                else -> null
            }
            stored?.let {
                val lan = it.lanUrl?.let(VirtualHost::normalizeUserUrl)
                val wan = it.wanUrl?.let(VirtualHost::normalizeUserUrl)
                EndpointConfig(it.serverId, lan, wan, EndpointPolicy.effectiveMode(s.networkMode, lan, wan))
            }
        },
    )

    /**
     * Main client: every request to the virtual host gets the auth header and the active endpoint.
     * Its own queue, with room for many requests to Jellyfin at once: all Kalena's requests go to
     * one host, and OkHttp's default (5 at a time, shared with every other client) had the covers,
     * the song playing and the live connection to Jellyfin queue up the pages' data behind them
     * (Rubén's note of 19-oct: everything took longer to load than it should).
     */
    /**
     * Closes the kept connections that are not in use (Jorge's review of 2.57.0): after a while in
     * the background, with the screen locked or with Kalena closed (the app stays alive for the
     * music), they are often dead though they look fine, and the first requests on coming back
     * waited on them until their time ran out (blank lists, then «No se ha podido cargar»).
     * Connections in use, such as the song playing, are left alone.
     */
    fun forgetIdleConnections() {
        bareClient.connectionPool.evictAll()
    }

    /** When Kalena last went to the background (elapsed realtime; 0 = not since it started), for every window. */
    @Volatile var stoppedAtElapsedRealtime = 0L

    val httpClient: OkHttpClient = bareClient.newBuilder()
        .dispatcher(okhttp3.Dispatcher().apply { maxRequests = 64; maxRequestsPerHost = 16 })
        .addInterceptor(AuthInterceptor({ sessionManager.authorizationHeader() }, { sessionManager.onUnauthorized() }, { endpoints.currentEndpoint() }))
        .addInterceptor(EndpointInterceptor(endpoints))
        .pingInterval(30, TimeUnit.SECONDS)
        .build()

    /**
     * Pictures from Jellyfin, in their own queue: a page full of covers never holds up its data,
     * nor the song that plays.
     */
    private val imageClient: OkHttpClient = httpClient.newBuilder()
        .dispatcher(okhttp3.Dispatcher().apply { maxRequests = 32; maxRequestsPerHost = 10 })
        .build()

    val api: JellyfinApi = Retrofit.Builder()
        .baseUrl(VirtualHost.BASE_URL)
        .client(httpClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(JellyfinApi::class.java)

    val cache = JsonDiskCache(File(app.cacheDir, "metadata"), json)
    val favorites = FavoritesStore()
    val library = LibraryRepository(api, sessionManager, cache, favorites, settings)
    val playlists = PlaylistRepository(app, api, sessionManager, cache, settings)

    /** Which songs are in some playlist, for the check in the song lists (Jorge's review of 2.57.0). */
    val playlistMembership = com.rubengb.kalena.data.repository.PlaylistMembership(
        appScope, library, playlists, JsonDiskCache(File(app.filesDir, "playlist-songs"), json),
    ).also { membership ->
        // Up to date every time Jellyfin is reachable again (and so on opening Kalena).
        appScope.launch {
            endpoints.state
                .map { it is com.rubengb.kalena.data.network.ConnectionState.Connected }
                .distinctUntilChanged()
                .collect { connected -> if (connected) membership.refresh() }
        }
    }
    val lyrics = LyricsRepository(
        api, bareClient, json, settings,
        // In files (not cache) so Android does not purge it: these are what you can read offline.
        cacheStore = JsonDiskCache(File(app.filesDir, "lyrics-cache"), json, maxEntries = LYRICS_CACHE_MAX),
        offlineStore = JsonDiskCache(File(app.filesDir, "offline/lyrics"), json),
        onlineStore = JsonDiskCache(File(app.filesDir, "lyrics-online"), json, maxEntries = LYRICS_CACHE_MAX),
        session = sessionManager,
        scope = appScope,
    )
    /** «Sincronizar letra» (3.6.8): how much each song's lyrics are moved, here and in Jellyfin. */
    val lyricsOffsets = com.rubengb.kalena.data.repository.LyricsOffsets(api, sessionManager, app.getSharedPreferences("lyrics_offsets", android.content.Context.MODE_PRIVATE), appScope)
    /** «Mejorar todas las letras» (3.1.3). */
    val lyricsUpgrade by lazy { com.rubengb.kalena.data.lyrics.LyricsUpgrade(File(app.filesDir, "lyrics-upgrade"), json, library::songsByPlays, lyrics::upgrade, internetAsked = { lyrics.internetAsked.get() }, allowed = { settings.current.let { it.lyricsFromInternet && it.saveOnlineLyrics } }) }
    /** «Traducir letras»: Google Translate (Gemini went in 3.8.0, Rubén, 17-dic). */
    val translator by lazy {
        com.rubengb.kalena.data.lyrics.LyricsTranslator(bareClient, json, api, sessionManager, File(app.filesDir, "lyrics-translations"), appScope)
    }
    /** Artist and album pages as Apple Music shows them (logo, header picture, colours). */
    /** The cover of what a station says is on (Radio's card in Material and Galaxy). */
    val liveCovers by lazy { com.rubengb.kalena.data.radio.LiveCover(bareClient, json) { q -> library.search(q).songs } }
    val appleLooks = com.rubengb.kalena.data.artwork.AppleLooks(bareClient, json, JsonDiskCache(File(app.filesDir, "apple-looks"), json, maxEntries = APPLE_CACHE_MAX))
    /** «Fotos y logos de Apple Music»: every artist's photo, background and logo saved in Jellyfin. */
    /** The artists whose Apple Music pictures were taken away (3.6.9). */
    val noApplePictures = com.rubengb.kalena.data.edit.NoApplePicturesStore(api, sessionManager, File(app.filesDir, "no_apple_pictures.txt"))
    val artistPhotos = com.rubengb.kalena.data.artwork.ArtistPhotos(
        api, library, appleLooks, bareClient, sessionManager,
        JsonDiskCache(File(app.filesDir, "apple-uploads"), json),
        appScope,
        pictures = { settings.current.applePictures },
        galaxy = { settings.current.playerStyle == com.rubengb.kalena.data.settings.PlayerStyle.GALAXY },
    )
    /** «Revisar la biblioteca» (Material, Rubén 13-nov): what does not come out, in a file to send. */
    val libraryReport = com.rubengb.kalena.data.library.LibraryReport(
        library, appleLooks, artistPhotos, File(app.cacheDir, "report"), appScope,
        sameCover = { art, ref -> com.rubengb.kalena.ui.components.sameCover(app, art, ref) },
        version = com.rubengb.kalena.BuildConfig.VERSION_NAME,
    )
    val users = UserRepository(app, api, sessionManager, settings, cache)
    /** «Editar» in a song's menu: the details, saved in Jellyfin. */
    val songEditor = com.rubengb.kalena.data.edit.SongEditor(api, sessionManager, json)

    // The live connection holds its place in a queue for as long as it is open: a queue of its own.
    val sync = SyncManager(appScope, httpClient.newBuilder().dispatcher(okhttp3.Dispatcher()).build(), json, sessionManager, endpoints, favorites) {
        library.invalidate()
        lyrics.invalidate()
    }

    val imageLoader: ImageLoader = kalenaImageLoader(app, { imageClient }, File(app.cacheDir, "images"))

    /** Photos of artists whose card has none, from another card of theirs. */
    val artistPhotoByName = com.rubengb.kalena.data.artwork.ArtistPhotoByName(api, sessionManager)

    /** Which big covers move (animated WebP / GIF uploaded to Jellyfin). */
    val animatedCovers = com.rubengb.kalena.data.artwork.AnimatedCovers(imageClient, File(app.cacheDir, "animated-covers.txt")).also { covers ->
        // Only an animated cover stands still as its album's «Miniatura» (Jorge's note of 20-oct, point 1).
        com.rubengb.kalena.domain.model.AnimatedPrimaries.isAnimated = covers::isKnownAnimated
        appScope.launch(Dispatchers.IO) { runCatching { covers.warmUp() } }
    }

    /** 3.12.5: Apple Music's genre of each song saved in Jellyfin, with «Guardar géneros en Jellyfin» on. */
    val genreWriter = com.rubengb.kalena.data.genres.GenreWriter(
        api, server = { sessionManager.activeSession()?.serverId }, user = { sessionManager.activeSession()?.userId },
        originals = com.rubengb.kalena.data.genres.GenreOriginals(File(app.filesDir, "genre-originals")), wanted = { settings.current.genresToJellyfin },
    )

    /** 3.12.0: each song's genre as Apple Music gives it (Buscar's genres). */
    val appleGenres = com.rubengb.kalena.data.genres.AppleGenres(
        library, appleLooks, JsonDiskCache(File(app.filesDir, "apple-genres"), json), appScope,
        server = { sessionManager.activeSession()?.serverId },
        inFront = {
            runCatching { androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) }.getOrDefault(true)
        },
        writer = genreWriter,
    ).also { g ->
        library.appleSongGenres = { g.songGenres() }
        library.liteFile = File(app.filesDir, "songs-lite.json.gz")
    }

    /** «Portadas animadas de Apple Music» saved in Jellyfin as animated WebP (3.6.0). */
    val motionCovers = com.rubengb.kalena.data.artwork.MotionCovers(
        api, library, appleLooks, animatedCovers,
        JsonDiskCache(File(app.filesDir, "apple-motion-uploads"), json),
        appScope,
        server = { sessionManager.activeSession()?.serverId },
        sameCover = { art, ref -> com.rubengb.kalena.ui.components.sameCover(app, art, ref) },
        frames = { url, side, fps, count, each ->
            // The video's pieces kept on the phone, as the moving covers shown (MediaCaches.motionCache).
            val sources = androidx.media3.datasource.cache.CacheDataSource.Factory()
                .setCache(mediaCaches.motionCache)
                .setUpstreamDataSourceFactory(androidx.media3.datasource.DefaultDataSource.Factory(app))
                .setFlags(androidx.media3.datasource.cache.CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
            com.rubengb.kalena.data.artwork.MotionFrames.extract(app, bareClient, sources, url, side, fps, count, each)
        },
    )

    // ---- Playback
    val playerState = PlayerSharedState()

    /**
     * «Borrar caché» (Jorge's note of 19-oct, point 1): pictures and data kept to show at once are
     * forgotten and asked again from Jellyfin. Downloads and the songs' cache stay.
     */
    suspend fun clearShownCache() {
        imageLoader.memoryCache?.clear()
        @OptIn(coil3.annotation.ExperimentalCoilApi::class)
        imageLoader.diskCache?.clear()
        library.invalidate()
        animatedCovers.forget()
        com.rubengb.kalena.wear.WearStates.forget(app)
    }

    /** Keeps on disk which artists have a photo changed by hand (read at once on the next start). */
    suspend fun saveCustomArtistPhotos() {
        val ids = com.rubengb.kalena.data.edit.CustomArtistPhotos.ids
        kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { File(app.filesDir, "custom_artist_photos.txt").writeText(ids.joinToString("\n")) } }
    }

    /** Keeps on disk which songs have a cover of their own (read at once on the next start). */
    suspend fun saveCustomCovers() {
        val ids = com.rubengb.kalena.data.edit.CustomSongCovers.ids
        kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { File(app.filesDir, "custom_covers.txt").writeText(ids.joinToString("\n")) } }
    }

    /** A page to open, asked from outside the app (the widget): kind and id, taken once by the screens. */
    val openRequests = kotlinx.coroutines.flow.MutableStateFlow<Pair<String, String>?>(null)

    /** In-app updates from the GitHub releases of Kalena. */
    val updates = com.rubengb.kalena.data.update.UpdateManager(app, settings, appScope, json)

    // ---- Song identification ("Identificar canción"), test phase with AudD. The token is typed in
    // the app and kept encrypted on the device (never in the repository or the APK). To move the
    // requests to Kalena's own server later, only the AudD endpoint changes.
    val auddTokens by lazy {
        com.rubengb.kalena.data.recognition.AuddTokenStore(app, KeystoreCipher(alias = "kalena_audd_key"))
    }
    val recognitionTrialLog by lazy {
        com.rubengb.kalena.data.recognition.RecognitionTrialLog(File(app.filesDir, "recognition/trial-log.jsonl"), json)
    }
    /** Order chosen for each playlist (kept until another is chosen). */
    val playlistSort by lazy { com.rubengb.kalena.data.settings.PlaylistSortStore(app) }
    /** Biblioteca's pinned row (style Material). */
    val libraryPins by lazy { com.rubengb.kalena.data.library.LibraryPins(File(app.filesDir, "library/pins.json"), json) }
    /** «Dónde aparece», the same on every device of the account (kept in Jellyfin). */
    val playlistModesSync by lazy { com.rubengb.kalena.data.settings.PlaylistModesSync(api, sessionManager, settings, json, File(app.filesDir, "library/playlist-modes-pending")) }

    /** Buscar's «Recientes» (style Material). */
    val recentSearches by lazy { com.rubengb.kalena.data.search.RecentSearches(File(app.filesDir, "search/recent.json"), json) }

    /** What the player did with the sound, song by song (3.6.13: micro cuts, songs without sound). */
    val soundLog by lazy { com.rubengb.kalena.player.audio.SoundLog(File(app.filesDir, "sound/log.txt")) }

    val identifyHistory by lazy {
        com.rubengb.kalena.data.recognition.IdentifyHistory(File(app.filesDir, "recognition/history.json"), json)
    }
    /** Kalena's own listening history (source of Kalena Recap), shared through the Jellyfin account. */
    val listeningLog by lazy { com.rubengb.kalena.data.recap.ListeningLog(File(app.filesDir, "listening"), json) }
    /** The songs usually skipped, for «Reproducción automática» (3.19.20). */
    val skipLog by lazy { com.rubengb.kalena.data.recap.SkipLog(File(app.filesDir, "skips.json"), json) }
    val listeningLogSync by lazy {
        com.rubengb.kalena.data.recap.ListeningLogSync(api, sessionManager, listeningLog, json, identity.deviceId)
    }
    /** Listens without connection, for Jellyfin when it is back (3.19.15). */
    val pendingPlays by lazy {
        com.rubengb.kalena.player.scrobble.PendingPlays(
            File(app.filesDir, "plays-pending.json"), json, api, { sessionManager.activeSession()?.userId }, { listeningLogSync.resetMark() },
        )
    }
    /** «Reiniciar reproducciones»: Jellyfin's play counts and Kalena's history (Ajustes, as often as wanted). */
    val playsReset by lazy {
        com.rubengb.kalena.data.recap.PlaysReset(api, sessionManager, listeningLogSync, appScope) {
            appScope.launch { library.invalidate() }
        }
    }
    /** «Separar colaboraciones»: one artist per name in Jellyfin (Ajustes, administrators). */
    val collaborations by lazy {
        com.rubengb.kalena.data.library.CollaborationSplitter(api, { sessionManager.activeSession()?.userId }, appScope) {
            appScope.launch { library.invalidate() }
        }
    }
    /** Same identified-songs history on all the user's devices (through their Jellyfin account). */
    /** The order of the playlists, shared between the user's devices through Jellyfin. */
    val playlistOrder by lazy {
        com.rubengb.kalena.data.repository.PlaylistOrderStore(app, api, sessionManager, json, appScope)
    }

    val identifyHistorySync by lazy {
        com.rubengb.kalena.data.recognition.IdentifyHistorySync(api, sessionManager, identifyHistory, json)
    }
    val songRecognition by lazy {
        com.rubengb.kalena.data.recognition.SongRecognitionService(
            // Shazam, as SongRec does it (Jorge's list of 8-nov: AudD is not viable).
            provider = com.rubengb.kalena.data.recognition.ShazamRecognitionProvider(bareClient, json),
            audio = com.rubengb.kalena.data.recognition.MicrophoneCapture(app),
            record = { entry ->
                try {
                    recognitionTrialLog.add(entry)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // The test record is a convenience: never break an identification for it.
                }
            },
            hasInternet = { com.rubengb.kalena.data.recognition.InternetCheck.available(app) },
            debugLog = { if (com.rubengb.kalena.BuildConfig.DEBUG) android.util.Log.d("KalenaIdentify", it) },
        )
    }
    val mediaCaches = com.rubengb.kalena.player.cache.MediaCaches(app, settings, appScope)
    val playerFactory: PlayerFactory = PlayerFactory(app, httpClient) { cachingSources.playback }
    val cachingSources: com.rubengb.kalena.player.cache.CachingDataSources by lazy {
        com.rubengb.kalena.player.cache.CachingDataSources(mediaCaches, settings, playerFactory.networkDataSourceFactory)
    }
    val offline: com.rubengb.kalena.offline.OfflineManager by lazy {
        com.rubengb.kalena.offline.OfflineManager(app, mediaCaches, playerFactory.networkDataSourceFactory, httpClient, settings, networkMonitor, lyrics, identity, json, appScope) {
            endpoints.currentEndpoint() != null
        }
    }
    val queuePersistence = QueuePersistence(File(app.filesDir, "queue.json"), json)
    /** Live radio (Jorge's list of 26-oct): the stations added in Ajustes → Radio. */
    val radio by lazy { com.rubengb.kalena.data.radio.RadioStore(app, bareClient, "Kalena/${com.rubengb.kalena.BuildConfig.VERSION_NAME}") }
    val streamResolver = StreamResolver(settings, networkMonitor, library, identity, { offline }, mediaCaches, { uuid -> radio.find(uuid) })
    val player = PlayerConnection(app, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), library, settings).also { p ->
        p.keepGoing = { last, not, count ->
            val month = java.time.YearMonth.now()
            // What this phone heard these days: Jellyfin's own dates may be hours old here.
            val heard = HashMap<String, Long>()
            (listeningLog.month(month.minusMonths(1)) + listeningLog.month(month)).forEach { heard.merge(it.id, it.t, ::maxOf) }
            val skips = skipLog.all()
            // What was skipped on the way says nothing of what is wanted now.
            val seeds = last.dropLast(1).filter { (skips[it] ?: 0) == 0 } + last.takeLast(1)
            library.keepGoing(seeds, not, playlistMembership.contents.value.values, heard, skips, count, mayReadLibrary = !networkMonitor.status.value.metered)
        }
        p.ownName = { identity.deviceName }
        // A playlist started from Kalena: «Última escuchada» in the playlists' order.
        p.onPlayContext = { context ->
            if (context.type == com.rubengb.kalena.domain.model.ContextType.PLAYLIST) context.id?.let { playlistOrder.markPlayed(it) }
            else if (context.type == com.rubengb.kalena.domain.model.ContextType.ALBUM || context.type == com.rubengb.kalena.domain.model.ContextType.ARTIST) context.id?.let { com.rubengb.kalena.ui.library.LibraryOrderStore.markHeard(it) }
        }
    }

    /** Tells Kalena on the watch when music plays here (its icon on the watch face). */
    val wearNowPlaying by lazy { com.rubengb.kalena.wear.WearNowPlayingNotifier(app, appScope) }

    /** Tells Kalena on the watch what plays the moment it changes (watch 1.3.0). */
    val wearState by lazy { com.rubengb.kalena.wear.WearStatePusher(app, this, appScope) }

    /** The phone's music volume changing, for [wearState]. */
    val wearVolume by lazy { com.rubengb.kalena.wear.WearVolumeWatcher(app) { wearState.volumeChanged() } }

    /** «Temporizador de apagado»: one timer for the phone's player and the watch. */
    val sleepTimer by lazy { com.rubengb.kalena.player.SleepTimer(player, appScope) }

    /** Kalena Connect between the user's devices (control another one, move the music). */
    val connect = com.rubengb.kalena.connect.KalenaConnect(
        app, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), api, sessionManager, identity, library, player, sync, users, settings,
    )

    /** The home-screen widget, kept up to date with what plays (point 14 of Jorge's note of 16-oct). */
    val widgetUpdater by lazy { com.rubengb.kalena.widget.WidgetUpdater(app, appScope, player, library) }

    init {
        // Songs added or taken away: «No la tienes» of the identified ones is asked for again.
        appScope.launch {
            sync.events.filter { e ->
                e is com.rubengb.kalena.data.sync.LibraryEvent.FullRefresh || (e is com.rubengb.kalena.data.sync.LibraryEvent.Changed && (e.added.isNotEmpty() || e.removed.isNotEmpty()))
            }.collectLatest { kotlinx.coroutines.delay(30_000); com.rubengb.kalena.ui.material.libraryMatchesOld() }
        }
        appScope.launch { playlists.deleted.collect { if (it.isNotEmpty()) libraryPins.remove(it) } }
        sessionManager.addLogoutListener {
            cache.clear()
            com.rubengb.kalena.ui.library.LibraryOrderStore.forgetHeard()
            com.rubengb.kalena.ui.material.forgetLibraryMatches()
            favorites.clear()
            users.clear()
            lyrics.invalidate()
            queuePersistence.clear()
            File(app.filesDir, "covers").deleteRecursively()
            File(app.filesDir, "avatar.jpg").delete()
            File(app.filesDir, "custom_covers.txt").delete()
            com.rubengb.kalena.data.edit.CustomSongCovers.ids = emptySet()
            File(app.filesDir, "custom_artist_photos.txt").delete()
            com.rubengb.kalena.data.edit.CustomArtistPhotos.ids = emptySet()
            noApplePictures.clear()
            // Buscar's genres, decades and shortcuts were the old library's (review of 3.11.0).
            com.rubengb.kalena.ui.material.SearchExploreData.clear()
            library.forgetLiteSongs()
            appScope.launch { skipLog.clear() }
            appleGenres.cancel()
            com.rubengb.kalena.ui.material.SearchCategories.kept = null
            settings.update { it.copy(localPlaylistCovers = emptyMap(), localAvatarPath = null, localDisplayName = null) }
        }
        // The songs with a cover of their own (2.35.0): the last known list at once, from disk.
        val customCovers = File(app.filesDir, "custom_covers.txt")
        com.rubengb.kalena.data.edit.CustomSongCovers.ids =
            runCatching { customCovers.takeIf { it.exists() }?.readLines()?.filter { it.isNotBlank() }?.toSet() }.getOrNull().orEmpty()
        val customArtists = File(app.filesDir, "custom_artist_photos.txt")
        com.rubengb.kalena.data.edit.CustomArtistPhotos.ids =
            runCatching { customArtists.takeIf { it.exists() }?.readLines()?.filter { it.isNotBlank() }?.toSet() }.getOrNull().orEmpty()
        // Gemini went in 3.8.0 (Rubén, 17-dic): a key saved before is wiped from the device.
        appScope.launch(Dispatchers.IO) {
            runCatching { File(app.filesDir, "datastore/gemini.preferences_pb").delete() }
            runCatching { java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.takeIf { it.containsAlias("kalena_gemini_key") }?.deleteEntry("kalena_gemini_key") }
        }
        com.rubengb.kalena.offline.OfflineArtwork.init(File(app.filesDir, "offline/artwork"))
        com.rubengb.kalena.ui.library.LibraryOrderStore.init(app)
        // «Quitar imágenes de Apple Music» (3.6.9): what this device knows at once, then the user's other devices'.
        noApplePictures.loadLocal()
        // Each time a user is signed in (the session is read from disk a moment after starting).
        appScope.launch {
            sessionManager.state.map { (it as? com.rubengb.kalena.data.session.SessionState.Active)?.session?.userId }
                .distinctUntilChanged()
                .collect { user -> if (user != null) runCatching { noApplePictures.mergeFromJellyfin() } }
        }
        sync.start()
        widgetUpdater.start()
        widgetUpdater.watchStyle(settings.settings.map { it.playerStyle })
        // «Traducir letras» (Rubén, 23-oct): with the translation on, the song playing and the next
        // ones (three since 3.0.0) are translated ahead, with the lyrics open or not, so the Spanish is there when the
        // lyrics are looked at (it used to start only then, and could take the whole song).
        appScope.launch {
            combine(
                translator.enabled,
                player.state.map { s -> listOfNotNull(s.current) + s.upcoming.take(3).map { it.song } }.distinctUntilChanged { a, b -> a.map { it.id } == b.map { it.id } },
            ) { on, songs -> if (on) songs else emptyList() }
                .distinctUntilChanged { a, b -> a.map { it.id } == b.map { it.id } }
                .collectLatest { songs ->
                    for (song in songs) {
                        try {
                            val found = (lyrics.lyricsFor(song) as? com.rubengb.kalena.data.repository.LyricsResult.Found)?.lyrics
                            val shown = lyrics.better(song, found) ?: found ?: continue
                            translator.prefetch(song.id, shown)
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            // Tried again when the lyrics are opened.
                        }
                    }
                }
        }
        // Downloaded playlists follow their playlists (3.19.15): the light reading Kalena does already
        // tells which changed; one changed here is read again also when only its order did.
        appScope.launch {
            // (And again when Jellyfin is back: it may have gone away halfway.)
            val connected = endpoints.state.map { it is com.rubengb.kalena.data.network.ConnectionState.Connected }.distinctUntilChanged()
            combine(playlistMembership.contents, offline.collections, connected) { all, _, on -> all.takeIf { on }.orEmpty() }
                .collect { all -> all.forEach { (id, ids) -> if (offline.isPlaylistBehind(id, ids)) followPlaylist(id) } }
        }
        appScope.launch { playlists.changes.collect { id -> if (offline.isCollectionDownloaded(id)) followPlaylist(id) } }
        appScope.launch { pruneArtworkCache() }
        // Lyrics used to be kept in the purgeable cache dir (up to 1.5.0).
        appScope.launch(Dispatchers.IO) { File(app.cacheDir, "lyrics").deleteRecursively() }
        // Profile (name and photo shown in the tab bar): the last known one is restored at once
        // from disk, and it is refreshed from Jellyfin as soon as the server is reachable — at
        // start-up the endpoint is usually still being resolved, so asking only when the session
        // becomes active could fail and leave the placeholder until Profile was opened.
        appScope.launch {
            combine(sessionManager.state, endpoints.state) { session, connection ->
                (session is SessionState.Active) to (connection is com.rubengb.kalena.data.network.ConnectionState.Connected)
            }
                .distinctUntilChanged()
                .collect { (active, connected) ->
                    if (!active) return@collect
                    if (connected) launch { listeningLogSync.flush() }
                    if (connected) launch { pendingPlays.flush() }
                    if (connected) launch { offline.retryFailed() }
                    // Then from Jellyfin (another device may have put one): kept on disk, and the
                    // lists read again if it changed.
                    if (connected) launch {
                        val before = com.rubengb.kalena.data.edit.CustomSongCovers.ids
                        songEditor.loadCustomCovers()
                        val now = com.rubengb.kalena.data.edit.CustomSongCovers.ids
                        if (now != before) {
                            saveCustomCovers()
                            library.invalidate()
                        }
                    }
                    users.restore()
                    if (connected) {
                        users.refresh()
                        // (Kalena Connect off in the car: not offered to be controlled.)
                        users.reportCapabilities(controllable = !connect.offOnceKnown())
                    }
                }
        }
        // «Tab S10 FE de Rubén»: the device is named after its owner in Kalena Connect and Jellyfin.
        appScope.launch {
            combine(settings.settings, users.profile, sessionManager.state) { s, profile, state ->
                s.localDisplayName ?: profile?.name ?: (state as? SessionState.Active)?.session?.userName
            }
                .distinctUntilChanged()
                .collect { identity.ownerName = it }
        }
    }

    private suspend fun followPlaylist(id: String) {
        try {
            offline.syncPlaylist(id, library.playlistSongs(id))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // Without connection: when it is back.
        }
    }

    private fun pruneArtworkCache() {
        val dir = File(app.cacheDir, "artwork")
        val files = dir.listFiles() ?: return
        val maxAge = 30L * 24 * 3600 * 1000
        val now = System.currentTimeMillis()
        files.filter { now - it.lastModified() > maxAge }.forEach { it.delete() }
    }

    companion object {
        /** About 2–5 KB each: a few MB at most. */
        const val LYRICS_CACHE_MAX = 3000
        /**
         * What is known from Apple Music: four entries an album (it, its moving cover, its look and
         * its footer) and one an artist; 3000 left a big library forgetting, and asking again, what
         * it had found (13-nov).
         */
        const val APPLE_CACHE_MAX = 15000
    }
}

/**
 * Kalena's picture loader (also built by the tests, the same way): a memory cache of a fifth of
 * the app's memory, 300 MB on disk, and Jellyfin's pictures through [client].
 */
fun kalenaImageLoader(context: android.content.Context, client: () -> OkHttpClient, dir: File): ImageLoader = ImageLoader.Builder(context)
    .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.20).build() }
    .diskCache {
        DiskCache.Builder()
            .directory(dir.toOkioPath())
            .maxSizeBytes(300L * 1024 * 1024)
            .build()
    }
    // A picture from the server fades in; one already on the phone (disk) shows at once, as one
    // still in memory always did (Rubén, 10-nov: «que salga la foto rápido»).
    .transitionFactory(NetworkOnlyCrossfade)
    .components {
        // Jellyfin image URLs carry a content tag, so they are cached whatever the headers say
        // (Coil 3's default: cache headers are not followed).
        add(coil3.network.okhttp.OkHttpNetworkFetcherFactory(callFactory = { client() }))
        // Animated covers (animated WebP and GIF): Android's own decoder from Android 9 on.
        if (android.os.Build.VERSION.SDK_INT >= 28) add(coil3.gif.AnimatedImageDecoder.Factory())
        else add(coil3.gif.GifDecoder.Factory())
    }
    .build()

/** Coil's cross-fade (200 ms) only for pictures that came over the network. */
object NetworkOnlyCrossfade : coil3.transition.Transition.Factory {
    private val fade = coil3.transition.CrossfadeTransition.Factory()
    override fun create(target: coil3.transition.TransitionTarget, result: coil3.request.ImageResult): coil3.transition.Transition =
        if (result is coil3.request.SuccessResult && result.dataSource == coil3.decode.DataSource.NETWORK) fade.create(target, result)
        else coil3.transition.Transition.Factory.NONE.create(target, result)
}

