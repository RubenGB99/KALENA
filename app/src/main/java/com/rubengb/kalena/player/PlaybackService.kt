package com.rubengb.kalena.player

import android.app.PendingIntent
import android.content.Intent
import android.media.AudioDeviceInfo
import android.os.Build
import android.os.Bundle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.rubengb.kalena.MainActivity
import com.rubengb.kalena.R
import com.rubengb.kalena.KalenaApp
import com.rubengb.kalena.di.AppContainer
import com.rubengb.kalena.core.AppException
import com.rubengb.kalena.data.jellyfin.JellyfinJson
import com.rubengb.kalena.data.radio.Radio
import com.rubengb.kalena.data.radio.RadioLive
import com.rubengb.kalena.data.session.SessionState
import com.rubengb.kalena.domain.model.DeliveryMethod
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.player.audio.AudioOutputInspector
import com.rubengb.kalena.player.audio.CrossfadeController
import com.rubengb.kalena.player.audio.EqualizerCapabilities
import com.rubengb.kalena.player.audio.EqualizerController
import com.rubengb.kalena.player.audio.Normalization
import com.rubengb.kalena.player.audio.VolumeMixer
import com.rubengb.kalena.player.scrobble.JellyfinPlaybackSink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer

/**
 * Background playback: owns the ExoPlayer and the MediaLibrarySession used by the app UI,
 * the media notification, lock screen, Bluetooth/headset buttons and Android Auto.
 */
class PlaybackService : MediaLibraryService() {

    private lateinit var container: AppContainer
    private val scope = MainScope()

    private lateinit var player: ExoPlayer
    private lateinit var session: MediaLibrarySession
    private lateinit var mixer: VolumeMixer
    private lateinit var reporter: PlaybackReporter
    private lateinit var crossfade: CrossfadeController
    private lateinit var equalizer: EqualizerController
    private lateinit var inspector: AudioOutputInspector
    private lateinit var soundWatcher: com.rubengb.kalena.player.audio.SoundWatcher
    private lateinit var persistence: QueuePersistence
    private lateinit var browseTree: BrowseTree

    private var floatOutput = false
    private var bitPerfectNoticeShown = false
    private var pausedByNoisy = false
    private var pausedByNoisyAt = 0L
    private var persistJob: Job? = null
    private var recoveryJob: Job? = null
    private var recoveryAttempts = 0
    private var radioRetries = 0
    /** When a radio station was paused (0: not paused): play goes back to the live (Jorge, point 4). */
    private var radioPausedAt = 0L
    private var lastRecoveryAt = 0L
    private lateinit var preloader: com.rubengb.kalena.player.cache.Preloader
    /** Times of recent automatic skips: guards against a cascade of skipped songs. */
    private val recentSkips = ArrayDeque<Long>()
    private val searchResults = HashMap<String, List<MediaItem>>()

    override fun onCreate() {
        CloseRules.closedByUser = false
        super.onCreate()
        container = (application as KalenaApp).container
        val settings = container.settings.current
        floatOutput = settings.bitPerfect && Build.VERSION.SDK_INT >= 34

        player = container.playerFactory.createMain(floatOutput)
        mixer = VolumeMixer(player)
        persistence = container.queuePersistence
        browseTree = BrowseTree(container.library, { container.settings.current.favorites }) { container.radio.stations.value }
        equalizer = EqualizerController(container.playerState)
        inspector = AudioOutputInspector(this, container.playerState)
        container.playerState.updateDiagnostics { it.copy(floatOutput = floatOutput) }
        // Kalena on the watch learns what plays the moment it changes (watch 1.3.0).
        container.player.connect()
        container.wearState.start()
        container.wearVolume.start()

        session = MediaLibrarySession.Builder(this, player, LibraryCallback())
            .setSessionActivity(sessionActivity())
            .build()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply { setSmallIcon(R.drawable.ic_notification) }
        )

        reporter = PlaybackReporter(
            player, scope, container.appScope,
            listOf(
                JellyfinPlaybackSink(container.api, container.pendingPlays),
                com.rubengb.kalena.player.scrobble.ListeningLogSink(container.listeningLog, container.listeningLogSync),
                container.skipLog,
            ),
        )
        crossfade = CrossfadeController(
            main = player,
            mixer = mixer,
            scope = scope,
            createSecondary = {
                container.playerFactory.createSecondary(floatOutput).also { it.setAudioSessionId(player.audioSessionId) }
            },
            settings = { container.settings.current },
            normalizationFor = { item -> normalizationFactor(item) },
            onFadingChanged = { fading ->
                container.playerState.updateDiagnostics { it.copy(crossfadeActive = fading) }
                updateProcessingFlag()
            },
        )

        preloader = com.rubengb.kalena.player.cache.Preloader(
            player, container.mediaCaches, container.cachingSources, container.settings, container.networkMonitor, scope,
            converted = container.streamResolver::converted,
            onConverted = ::useConverted,
        )
        player.addListener(PlayerEvents())
        player.addAnalyticsListener(inspector)
        // 3.6.13: the sound log (only listens).
        soundWatcher = com.rubengb.kalena.player.audio.SoundWatcher(
            player, container.soundLog, getSystemService(android.media.AudioManager::class.java),
            outputName = {
                container.playerState.diagnostics.value.device?.let { d -> listOfNotNull(d.kind.label, d.name?.takeIf { it.isNotBlank() }).joinToString(" · ") }
            },
            fading = { crossfade.isFading },
        )
        player.addAnalyticsListener(soundWatcher)
        watchSound()
        inspector.onDevicesChanged = ::onOutputDevicesAdded
        inspector.onPreferredLost = { player.setPreferredAudioDevice(null) }
        inspector.start()
        reporter.start()
        crossfade.start()
        equalizer.attach(player.audioSessionId, settings)

        observeSettings()
        observeEqualizerCapabilities()
        observeSession()
        observeFavorites()
        restoreQueue()
        periodicSave()
        updateFavoriteButton()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession = session

    // The widget's buttons arrive here as media keys (3.6.37); noted in «Registro del sonido».
    override fun onStartCommand(intent: android.content.Intent?, flags: Int, startId: Int): Int {
        if (intent?.getBooleanExtra(com.rubengb.kalena.widget.WidgetTouches.EXTRA_FROM_WIDGET, false) == true) {
            @Suppress("DEPRECATION")
            val key = intent.getParcelableExtra<android.view.KeyEvent>(android.content.Intent.EXTRA_KEY_EVENT)
            val what = when (key?.keyCode) {
                android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> "reproducir/pausa"
                android.view.KeyEvent.KEYCODE_MEDIA_NEXT -> "siguiente"
                android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS -> "anterior"
                else -> "?"
            }
            com.rubengb.kalena.widget.widgetLog(this, "Widget: botón «$what» recibido (canción: ${player.currentMediaItem?.mediaMetadata?.title ?: "ninguna"}, sonando: ${player.isPlaying})")
            // And what came of it, a moment later.
            android.os.Handler(mainLooper).postDelayed({
                com.rubengb.kalena.widget.widgetLog(this, "Widget: después — canción: ${player.currentMediaItem?.mediaMetadata?.title ?: "ninguna"}, sonando: ${player.isPlaying}")
            }, 3_000)
        }
        return super.onStartCommand(intent, flags, startId)
    }

    /**
     * Kalena closed from the recent apps: the music stops too (Rubén, 22-dic: «al cerrar Kalena que
     * deje de sonar la música, me molesta que siga sonando si he cerrado la aplicación»). Only with
     * Android Auto connected does it go on: the phone's apps get closed while driving.
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        // Only Kalena's own window: the widget's playlists open a little task of their own that
        // closes at once, and that must not stop what it has just started (review of 3.11.1).
        if (!CloseRules.isKalenaClosed(rootIntent?.component?.className)) return
        saveNow()
        val car = session.connectedControllers.any { it.packageName in CloseRules.CAR_PACKAGES }
        if (CloseRules.keepPlaying(carConnected = car, playing = player.playWhenReady && player.mediaItemCount > 0)) return
        CloseRules.closedByUser = true
        // Kalena's own connections to the service (the screen's, the watch's, the widget's, Kalena
        // Connect's) let go, so the service really ends: notification gone, the watch told at once.
        container.player.release()
        container.connect.releaseServiceController()
        pauseAllPlayersAndStopSelf()
    }

    override fun onDestroy() {
        container.wearNowPlaying.update(playing = false, title = null, artist = null, atOnce = true)
        container.wearVolume.stop()
        container.wearState.stop()
        preloader.cancel()
        saveNow()
        reporter.stop()
        crossfade.stop()
        inspector.stop()
        equalizer.release()
        scope.cancel()
        session.release()
        player.release()
        container.playerState.updateDiagnostics { it.copy(output = null, stream = null) }
        super.onDestroy()
    }

    // ------------------------------------------------------------------------------------------
    // Settings / session / favourites observers

    private fun observeSettings() {
        scope.launch {
            container.settings.settings.collect { s ->
                equalizer.apply(s)
                container.playerState.updateDiagnostics { it.copy(equalizerActive = equalizer.isActive) }
                inspector.bitPerfectRequested = s.bitPerfect
                applyNormalization()
                val wantFloat = s.bitPerfect && Build.VERSION.SDK_INT >= 34
                if (wantFloat != floatOutput && !bitPerfectNoticeShown) {
                    bitPerfectNoticeShown = true
                    container.playerState.notify("El modo bit-perfect se aplicará la próxima vez que se inicie la reproducción.")
                }
                if (s.favorites != favoritesShown) {
                    favoritesShown = s.favorites
                    updateFavoriteButton()
                }
            }
        }
    }

    /** «Favoritos» on: the heart in the notification and on the lock screen. */
    private var favoritesShown = true

    /** Remembers the device's equalizer capabilities so Settings can show them without playback. */
    private fun observeEqualizerCapabilities() {
        scope.launch {
            container.playerState.equalizer.collect { caps ->
                if (caps == null) return@collect
                val encoded = JellyfinJson.instance.encodeToString(EqualizerCapabilities.serializer(), caps)
                if (container.settings.current.equalizerCapabilitiesJson != encoded) {
                    container.settings.update { it.copy(equalizerCapabilitiesJson = encoded) }
                }
            }
        }
    }

    private fun observeSession() {
        scope.launch {
            container.sessionManager.state
                .map { it is SessionState.LoggedOut }
                .distinctUntilChanged()
                .collect { loggedOut ->
                    if (loggedOut) {
                        player.stop()
                        player.clearMediaItems()
                        persistence.clear()
                    }
                }
        }
    }

    private fun observeFavorites() {
        scope.launch {
            container.favorites.overrides.collect { overrides ->
                val item = player.currentMediaItem ?: return@collect
                val song = MediaItems.song(item) ?: return@collect
                val fav = overrides[song.id] ?: return@collect
                if (fav != song.isFavorite) {
                    player.replaceMediaItem(player.currentMediaItemIndex, MediaItems.withFavorite(item, fav))
                }
                updateFavoriteButton()
            }
        }
    }

    // ------------------------------------------------------------------------------------------
    // Queue persistence & restore

    /** The queue is being brought back by Media3 (headphones, the notification: [LibraryCallback.onPlaybackResumption]). */
    private var resuming = false

    private fun restoreQueue() {
        scope.launch {
            if (player.mediaItemCount > 0 || resuming) return@launch
            val state = container.sessionManager.state.first { it !is SessionState.Loading }
            if (state !is SessionState.Active && state !is SessionState.Expired) return@launch
            val saved = persistence.load() ?: return@launch
            if (player.mediaItemCount > 0 || resuming) return@launch // something started meanwhile
            val items = container.streamResolver.resolve(persistence.toMediaItems(saved))
            if (items.isEmpty()) return@launch
            // Kalena Connect may have brought the last song of another device meanwhile (3.5.0).
            if (player.mediaItemCount > 0 || resuming) return@launch
            player.setMediaItems(items, saved.index.coerceIn(0, items.size - 1), saved.positionMs)
            player.shuffleModeEnabled = saved.shuffle
            player.repeatMode = saved.repeatMode
            validateRestoredQueue()
        }
    }

    /** Removes songs that were deleted from Jellyfin while the app was closed. */
    private suspend fun validateRestoredQueue() {
        if (container.endpoints.awaitConnected(10_000) == null) return
        // Only Jellyfin's songs: stations («radio:…») are not Jellyfin items, and asking for them
        // removed the whole radio queue on every start (Jorge, 4-nov: «6 canciones de tu cola ya no
        // existen» with his 6 stations).
        fun checked(id: String) = !com.rubengb.kalena.data.radio.Radio.isRadio(id)
        val before = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }
        val ids = before.filter(::checked)
        if (ids.isEmpty()) return
        val existing = try {
            container.library.songsByIds(ids).map { it.id }.toSet()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            return
        }
        // The queue changed meanwhile (Kalena Connect brought another device's, 3.5.0): not this one's to check.
        if ((0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId } != before) return
        val missing = (0 until player.mediaItemCount).filter { player.getMediaItemAt(it).mediaId.let { id -> checked(id) && id !in existing } }
        if (missing.isEmpty()) return
        missing.sortedDescending().forEach { player.removeMediaItem(it) }
        container.playerState.notify(
            if (missing.size == 1) "Una canción de tu cola ya no existe en Jellyfin y se ha quitado."
            else "${missing.size} canciones de tu cola ya no existen en Jellyfin y se han quitado."
        )
    }

    private fun schedulePersist() {
        persistJob?.cancel()
        persistJob = scope.launch {
            delay(1_000)
            saveNow()
        }
    }

    private fun saveNow() {
        if (!::player.isInitialized) return
        val snapshot = persistence.snapshot(player) ?: return
        container.appScope.launch(Dispatchers.IO) { persistence.save(snapshot) }
    }

    /** Once a second: silence while playing goes to the sound log (3.6.13). */
    private fun watchSound() {
        scope.launch {
            while (isActive) {
                delay(1_000)
                soundWatcher.tick()
            }
        }
    }

    private fun periodicSave() {
        scope.launch {
            while (isActive) {
                delay(20_000)
                if (player.isPlaying) saveNow()
            }
        }
    }

    // ------------------------------------------------------------------------------------------
    // Normalisation / processing flags

    private fun normalizationFactor(item: MediaItem?): Float {
        val gain = Normalization.gainDb(
            container.settings.current.normalization,
            MediaItems.song(item),
            Normalization.isAlbumContinuous(player, item),
        )
        return Normalization.linear(gain)
    }

    private fun applyNormalization() {
        val item = player.currentMediaItem
        val gain = Normalization.gainDb(container.settings.current.normalization, MediaItems.song(item), Normalization.isAlbumContinuous(player, item))
        mixer.normalization = Normalization.linear(gain)
        container.playerState.updateDiagnostics { it.copy(normalizationDb = gain?.takeIf { g -> g < 0f }) }
        updateProcessingFlag()
    }

    private fun updateProcessingFlag() {
        val transcoded = MediaItems.delivery(player.currentMediaItem)?.method == DeliveryMethod.TRANSCODED
        inspector.processingActive = mixer.normalization < 1f || equalizer.isActive || crossfade.isFading || transcoded
    }

    private fun onCurrentItemChanged(item: MediaItem?) {
        applyNormalization()
        updateFavoriteButton()
        val delivery = MediaItems.delivery(item)
        container.playerState.updateDiagnostics { it.copy(delivery = delivery) }
        inspector.onDeliveryChanged(delivery?.method)
        inspector.currentFile = null
        val id = item?.mediaId ?: return
        if (Radio.isRadio(id)) {
            // A station is not a file of Jellyfin's. What was on the last time it played is old now.
            val index = player.currentMediaItemIndex
            if (index != C.INDEX_UNSET) RadioLive.withLiveTitle(item, "")?.let { player.replaceMediaItem(index, it) }
            return
        }
        scope.launch {
            val info = try {
                container.library.fileInfo(id)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                null
            }
            if (player.currentMediaItem?.mediaId == id) inspector.currentFile = info
        }
    }

    // ------------------------------------------------------------------------------------------
    // Notification favourite button

    private fun updateFavoriteButton() {
        if (!container.settings.current.favorites) {
            session.setCustomLayout(ImmutableList.of())
            return
        }
        val song = MediaItems.song(player.currentMediaItem)
        // A radio station cannot be a favourite of Jellyfin's.
        if (song != null && Radio.isRadio(song.id)) {
            session.setCustomLayout(ImmutableList.of())
            return
        }
        val favorite = song?.let { container.favorites.isFavorite(it.id, it.isFavorite) } ?: false
        val button = CommandButton.Builder()
            .setDisplayName(if (favorite) "Quitar de favoritos" else "Añadir a favoritos")
            .setIconResId(if (favorite) R.drawable.ic_favorite else R.drawable.ic_favorite_border)
            .setSessionCommand(SessionCommand(ACTION_TOGGLE_FAVORITE, Bundle.EMPTY))
            .build()
        session.setCustomLayout(ImmutableList.of(button))
    }

    private fun toggleFavorite() {
        val song = MediaItems.song(player.currentMediaItem) ?: return
        if (Radio.isRadio(song.id)) return
        val current = container.favorites.isFavorite(song.id, song.isFavorite)
        scope.launch {
            container.library.setFavorite(song.id, !current)
            updateFavoriteButton()
        }
    }

    // ------------------------------------------------------------------------------------------
    // Queue insertion & shuffle order

    private suspend fun enqueue(args: Bundle) {
        val json = JellyfinJson.instance
        val songs = try {
            json.decodeFromString(ListSerializer(Song.serializer()), args.getString(ARG_SONGS) ?: return)
        } catch (_: Exception) {
            return
        }
        val context = args.getString(ARG_CONTEXT)?.let {
            try { json.decodeFromString(PlaybackContext.serializer(), it) } catch (_: Exception) { null }
        }
        val next = args.getBoolean(ARG_NEXT, false)
        val items = container.streamResolver.resolve(songs.map { MediaItems.fromSong(it, context) })
        if (items.isEmpty()) return
        if (player.mediaItemCount == 0) {
            player.setMediaItems(items)
            player.prepare()
            player.play()
            return
        }
        fun auto(i: Int) = MediaItems.context(player.getMediaItemAt(i))?.isAutoplay == true
        val insertAt = when {
            next -> player.currentMediaItemIndex + 1
            player.shuffleModeEnabled -> player.mediaItemCount
            else -> endOfYours((0 until player.mediaItemCount).map(::auto), player.currentMediaItemIndex)
        }
        player.addMediaItems(insertAt, items)
        if (player.shuffleModeEnabled) placeInShuffleOrder(insertAt, items.size, next)
        container.playerState.notify(
            if (next) "Se reproducirá a continuación" else "Añadido a la cola"
        )
    }

    /** Current shuffle sequence as a list of playlist indices. */
    private fun shuffleSequence(): MutableList<Int> = shuffledIndices(player)

    /**
     * A song coming up is already on the phone, converted whole ([Preloader]): the queue plays that
     * one. Same song, same place.
     */
    private fun useConverted(from: MediaItem, to: MediaItem) {
        if (crossfade.isFading) return
        val index = (0 until player.mediaItemCount).firstOrNull { player.getMediaItemAt(it).localConfiguration?.uri == from.localConfiguration?.uri } ?: return
        if (index == player.currentMediaItemIndex) return
        // About to begin: left as it is, already being read.
        val left = player.duration - player.currentPosition
        if (index == player.nextMediaItemIndex && player.duration != C.TIME_UNSET && left < 10_000) return
        replaceKeepingOrder(player, index, to)
    }

    /** "Play next" / "Add to queue" must also behave as expected while shuffling. */
    private fun placeInShuffleOrder(start: Int, count: Int, next: Boolean) {
        val inserted = (start until start + count).toList()
        val order = shuffleSequence().filter { it !in inserted }.toMutableList()
        if (next) {
            val pos = order.indexOf(player.currentMediaItemIndex)
            order.addAll(if (pos < 0) 0 else pos + 1, inserted)
        } else {
            val auto = order.map { MediaItems.context(player.getMediaItemAt(it))?.isAutoplay == true }
            order.addAll(endOfYours(auto, order.indexOf(player.currentMediaItemIndex)), inserted)
        }
        applyShuffleOrder(order)
    }

    /**
     * Moves the song at [from] (its place in the list) to where the song at [to] is, in the order
     * it plays: with shuffle on, in the shuffled order, the list itself unchanged (Rubén's note of
     * 19-oct, point 6: songs could not be moved while shuffling).
     */
    private fun moveInQueue(from: Int, to: Int) {
        val count = player.mediaItemCount
        if (from !in 0 until count || to !in 0 until count || from == to) return
        if (!player.shuffleModeEnabled) {
            player.moveMediaItem(from, to)
            return
        }
        applyShuffleOrder(moveInOrder(shuffleSequence(), from, to) ?: return)
    }

    /** When shuffle is switched on (or a new shuffled queue starts) the current song goes first. */
    private fun shuffleWithCurrentFirst() {
        val count = player.mediaItemCount
        if (count <= 1) return
        val current = player.currentMediaItemIndex.coerceAtLeast(0)
        val others = (0 until count).filter { it != current }.shuffled()
        applyShuffleOrder(listOf(current) + others)
    }

    private fun applyShuffleOrder(order: List<Int>) {
        if (order.size != player.mediaItemCount) return
        player.setShuffleOrder(DefaultShuffleOrder(order.toIntArray(), System.nanoTime()))
    }

    // ------------------------------------------------------------------------------------------
    // Headsets / Bluetooth

    /**
     * Headphones back (Bluetooth, also LE Audio, wired or USB) after the music paused because they
     * left: it goes on by itself, if they come back within [RESUME_WINDOW_MS] (not hours later,
     * when they connect to something else).
     */
    private fun onOutputDevicesAdded(added: List<AudioDeviceInfo>) {
        if (!pausedByNoisy || !container.settings.current.resumeOnHeadsetReconnect) return
        if (System.currentTimeMillis() - pausedByNoisyAt > RESUME_WINDOW_MS) return
        val headphones = added.any {
            it.isSink && it.type in setOf(
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                26, // TYPE_BLE_HEADSET (Android 12+)
            )
        }
        if (headphones) {
            pausedByNoisy = false
            // Give Bluetooth a moment to finish routing before resuming.
            scope.launch {
                delay(1_500)
                if (!player.playWhenReady && player.mediaItemCount > 0) player.play()
            }
        }
    }

    // ------------------------------------------------------------------------------------------
    // Error handling & network recovery

    private fun handleError(error: PlaybackException) {
        val http = generateSequence(error.cause) { it.cause }.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
        val item = player.currentMediaItem
        val title = MediaItems.song(item)?.title ?: "la canción"
        if (item != null && Radio.isRadio(item.mediaId)) {
            handleRadioError(error, http?.responseCode, title)
            return
        }
        when {
            http?.responseCode == 401 -> {
                // The session is checked before it is ended (a refused conversion is not an expired
                // session: Jorge, 8-dic); the song is skipped meanwhile.
                container.sessionManager.onUnauthorized()
                container.playerState.notify("Jellyfin no ha dejado reproducir «$title»; se ha saltado.")
                skipAfterError()
            }
            http?.responseCode == 404 || http?.responseCode == 410 -> {
                container.playerState.notify("«$title» ya no existe en Jellyfin; se ha saltado.")
                removeCurrentAndContinue()
            }
            error.errorCode in FORMAT_ERRORS -> {
                if (MediaItems.delivery(item)?.method == DeliveryMethod.ORIGINAL && item != null) {
                    container.playerState.notify("Tu dispositivo no puede decodificar el formato original de «$title». Se reproduce transcodificado.")
                    retryTranscoded(item)
                } else {
                    container.playerState.notify("No se puede reproducir «$title» en este dispositivo.")
                    skipAfterError()
                }
            }
            error.errorCode in NETWORK_ERRORS || generateSequence(error.cause) { it.cause }.any { it is AppException } ->
                recoverAfterNetworkLoss()
            else -> {
                container.playerState.notify("Error al reproducir «$title».")
                skipAfterError()
            }
        }
    }

    /**
     * A radio station that fails (Jorge's list of 26-oct): it is never skipped, not even in the
     * car; it says so clearly and stays on it. A dropped connection (a tunnel, Wi-Fi to mobile
     * data) is retried by itself a few times, more slowly each time, without asking Jellyfin
     * anything: «Sin conexión» of Jellyfin does not touch the radio.
     */
    private fun handleRadioError(error: PlaybackException, httpCode: Int?, station: String) {
        if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
            player.seekToDefaultPosition()
            player.prepare()
            return
        }
        val network = error.errorCode in NETWORK_ERRORS && (httpCode == null || httpCode >= 500)
        if (!network || radioRetries >= RADIO_RETRIES) {
            radioRetries = 0
            container.playerState.setRadioReconnecting(false)
            container.playerState.notify(
                if (network) "No se puede conectar con «$station». Comprueba la conexión y vuelve a darle a reproducir."
                else "No se puede cargar «$station»: la emisora no responde o ha cambiado de dirección. Prueba más tarde o búscala de nuevo en Ajustes → Radio.",
            )
            return
        }
        radioRetries++
        container.playerState.setRadioReconnecting(true)
        if (radioRetries == 1) container.playerState.notify("Se ha cortado «$station». Reconectando…")
        recoveryJob?.cancel()
        recoveryJob = scope.launch {
            delay(2_000L shl (radioRetries - 1)) // 2, 4, 8, 16, 32 s
            // Something else was put on meanwhile: left alone.
            if (!Radio.isRadio(player.currentMediaItem?.mediaId) || player.playbackState != Player.STATE_IDLE) return@launch
            player.seekToDefaultPosition()
            player.prepare() // Paused meanwhile, it stays paused (see [recoverAfterNetworkLoss]).
        }
    }

    /**
     * Radio is live (Jorge's review of 2.46.0, point 4): after a pause, play goes back to what is on
     * now instead of carrying on from where it stopped (minutes behind, or cut off when the
     * station dropped the paused connection). It drops what was kept and connects again, from any
     * control: the app, the notification, headphones, the watch, Android Auto.
     */
    private fun radioAfterPause(playWhenReady: Boolean) {
        if (!Radio.isRadio(player.currentMediaItem?.mediaId)) {
            radioPausedAt = 0L
            return
        }
        if (!playWhenReady) {
            radioPausedAt = System.currentTimeMillis()
            return
        }
        if (radioPausedAt == 0L) return
        radioPausedAt = 0L
        player.seekToDefaultPosition()
        if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) player.prepare()
    }

    /** Another app plays music or video now (a satnav's voice is not that). */
    private fun otherMusic(): Boolean {
        val audio = getSystemService(android.media.AudioManager::class.java) ?: return false
        return audio.isMusicActive && audio.activePlaybackConfigurations.any {
            it.audioAttributes.usage == android.media.AudioAttributes.USAGE_MEDIA || it.audioAttributes.usage == android.media.AudioAttributes.USAGE_GAME
        }
    }

    /** Waits for the endpoint manager to find a working LAN/WAN endpoint and resumes in place. */
    private fun recoverAfterNetworkLoss() {
        val now = System.currentTimeMillis()
        recoveryAttempts = if (now - lastRecoveryAt < 30_000) recoveryAttempts + 1 else 1
        lastRecoveryAt = now
        if (recoveryAttempts > 6) {
            player.pause()
            container.playerState.notify("No se puede conectar con tu servidor Jellyfin. Reproducción en pausa.")
            return
        }
        recoveryJob?.cancel()
        recoveryJob = scope.launch {
            // Whether it goes on sounding is the player's own (kept through the error): never told to play
            // here (3.12.5: paused, or the headphones out, while it waited, the music came back on its own
            // with the connection). And when something else was put on meanwhile, there is nothing to do.
            fun waiting() = player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0
            if (recoveryAttempts == 1) container.playerState.notify("Conexión perdida. Reconectando…")
            container.endpoints.refresh()
            // The phone may sleep with the screen off: the wait has to notice the connection coming back.
            val awake = getSystemService(android.os.PowerManager::class.java)
                ?.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "Kalena:conexion")?.apply { setReferenceCounted(false) }
            if (player.playWhenReady) awake?.acquire(ConnectionWait.TOTAL_MS + 10_000L)
            val end = try {
                ConnectionWait.run(
                    connected = {
                        // Paused meanwhile: no hurry, the phone may sleep.
                        if (!player.playWhenReady && awake?.isHeld == true) awake.release()
                        container.endpoints.awaitConnected(it) != null
                    },
                    waiting = ::waiting,
                    other = ::playNextAvailableOffline,
                    long = { if (player.playWhenReady) container.playerState.notify("Sin conexión con Jellyfin. La música sigue sola si vuelve en unos minutos.") },
                )
            } finally {
                if (awake?.isHeld == true) awake.release()
            }
            when (end) {
                ConnectionWait.End.BACK -> {
                    // Another app sounding meanwhile (a video put on during the cut): not over it. Not
                    // looked at just after the cut, when what sounds may still be the end of this song.
                    val other = System.currentTimeMillis() - now > 5_000 &&
                        otherMusic()
                    if (other) {
                        player.pause()
                        container.playerState.notify("Vuelve la conexión con Jellyfin. Hay otra aplicación sonando: dale a reproducir para seguir.")
                    }
                    player.prepare() // keeps current item and position
                }
                ConnectionWait.End.LEFT -> Unit
                ConnectionWait.End.GIVEN_UP -> if (player.playWhenReady) {
                    // Paused for real: it does not start by itself much later.
                    player.pause()
                    container.playerState.notify("No se puede conectar con tu servidor Jellyfin. Reproducción en pausa.")
                }
            }
        }
    }

    /**
     * Routes playback to a connected output (speaker, Bluetooth, USB, wired…) chosen in the
     * device picker; -1 goes back to Android's automatic routing.
     */
    private fun setOutputDevice(id: Int) {
        val audioManager = getSystemService(android.media.AudioManager::class.java)
        val device = if (id < 0) null else audioManager.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.id == id }
        player.setPreferredAudioDevice(device)
        container.playerState.setPreferredOutput(device?.id)
        // The name shown in Kalena Connect and in the player follows the new device at once.
        inspector.preferredDeviceId = device?.id
    }

    /**
     * Jellyfin unreachable and the current song is not on the device: if the next song is
     * (downloaded or cached), continue with it instead of waiting. Never skips more than to
     * the first song available locally.
     */
    private fun playNextAvailableOffline(): Boolean {
        val current = player.currentMediaItemIndex
        if (current == C.INDEX_UNSET) return false
        if (container.mediaCaches.isAvailableLocally(player.currentMediaItem?.localConfiguration?.customCacheKey)) return false
        // In the order they play (3.12.5: with shuffle on it went down the list, through songs already heard).
        val order = if (player.shuffleModeEnabled) shuffleSequence() else (0 until player.mediaItemCount).toList()
        for (i in order.drop(order.indexOf(current) + 1)) {
            val key = player.getMediaItemAt(i).localConfiguration?.customCacheKey
            if (container.mediaCaches.isAvailableLocally(key)) {
                container.playerState.notify("Sin conexión con Jellyfin: sigue sonando la música guardada en el dispositivo.")
                player.seekTo(i, 0)
                player.prepare()
                return true
            }
        }
        return false
    }

    private fun retryTranscoded(item: MediaItem) {
        val index = player.currentMediaItemIndex
        val position = player.currentPosition
        scope.launch {
            val replacement = container.streamResolver.resolve(listOf(item), forceTranscode = true).first()
            // Skipped meanwhile (a mute song passed by quickly): leave the one playing now.
            if (player.currentMediaItemIndex != index || player.currentMediaItem?.mediaId != item.mediaId) return@launch
            player.replaceMediaItem(index, replacement)
            player.seekTo(index, position)
            player.prepare()
            player.play()
        }
    }

    private fun removeCurrentAndContinue() {
        val index = player.currentMediaItemIndex
        if (index == C.INDEX_UNSET) return
        val resume = player.playWhenReady
        player.removeMediaItem(index)
        if (player.mediaItemCount > 0) {
            player.prepare()
            if (resume) player.play()
        }
    }

    private fun skipAfterError() {
        val now = System.currentTimeMillis()
        while (recentSkips.isNotEmpty() && now - recentSkips.first() > 60_000) recentSkips.removeFirst()
        if (recentSkips.size >= 2) {
            // Several songs failing in a row is not a problem with one song: stop instead of
            // running through the whole queue.
            recentSkips.clear()
            container.playerState.notify("Varias canciones seguidas no se pueden reproducir. Reproducción en pausa.")
            player.pause()
            return
        }
        recentSkips.addLast(now)
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
            player.prepare()
            player.play()
        }
    }

    // ------------------------------------------------------------------------------------------

    private var lyricsJob: kotlinx.coroutines.Job? = null

    /**
     * Saves the lyrics of the song that starts (and of the next one) for offline use, a few
     * seconds after the change so skipping quickly through the queue requests nothing.
     */
    private fun saveLyricsForOffline(current: MediaItem?) {
        lyricsJob?.cancel()
        val songs = listOfNotNull(
            MediaItems.song(current),
            player.nextMediaItemIndex.takeIf { it != androidx.media3.common.C.INDEX_UNSET }?.let { MediaItems.song(player.getMediaItemAt(it)) },
        )
        if (songs.isEmpty()) return
        lyricsJob = container.appScope.launch {
            delay(4_000)
            songs.forEach { song ->
                try {
                    container.lyrics.prefetch(song)
                    // Better lyrics from the internet, ready (and saved in Jellyfin) before they are opened.
                    container.lyrics.improve(song)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Lyrics are optional: no connection, server error…
                }
            }
        }
    }

    /**
     * The song playing and the next one as Jellyfin has them now (Jorge's note of 19-oct, point 1:
     * a cover or a name changed in Jellyfin stayed old in the player, the notification, the widget
     * and the watch, since the queue keeps its own copy of each song). Only what changed is put in
     * place, keeping the stream, so the music never stops.
     */
    private fun refreshFromJellyfin() {
        val current = player.currentMediaItemIndex
        if (current == C.INDEX_UNSET) return
        val indices = listOf(current, player.nextMediaItemIndex).filter { it != C.INDEX_UNSET && it < player.mediaItemCount }.distinct()
        val songs = indices.mapNotNull { i -> MediaItems.song(player.getMediaItemAt(i))?.let { i to it } }
            .filterNot { Radio.isRadio(it.second.id) }
        if (songs.isEmpty()) return
        scope.launch {
            val fresh = try {
                container.library.songsByIds(songs.map { it.second.id }).associateBy { it.id }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                return@launch
            }
            songs.forEach { (index, old) ->
                val now = fresh[old.id] ?: return@forEach
                // Still there (the queue may have changed meanwhile)?
                if (index >= player.mediaItemCount) return@forEach
                val item = player.getMediaItemAt(index)
                if (item.mediaId != old.id || !MediaItems.changed(old, now)) return@forEach
                val favourite = container.favorites.isFavorite(now.id, now.isFavorite)
                player.replaceMediaItem(index, MediaItems.withSong(item, now.copy(playlistItemId = old.playlistItemId, isFavorite = favourite)))
            }
        }
    }

    /** Kalena on the watch shows its icon on the watch face while music plays here (watch 1.2.0). */
    private fun tellWatch() {
        val meta = player.mediaMetadata
        container.wearNowPlaying.update(player.isPlaying, meta.title?.toString(), meta.artist?.toString())
    }

    /** The next songs in the order they will play (shuffle included), for the widget (3.6.35). */
    private fun upNextItems(): List<androidx.media3.common.MediaItem> {
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return emptyList()
        val out = ArrayList<androidx.media3.common.MediaItem>(com.rubengb.kalena.widget.WidgetUpdater.UP_NEXT)
        val start = player.currentMediaItemIndex
        var i = start
        // «Repetir todo»: after the last, the first again (review); «repetir una» goes on as off.
        val repeat = if (player.repeatMode == Player.REPEAT_MODE_ALL) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
        repeat(com.rubengb.kalena.widget.WidgetUpdater.UP_NEXT) {
            i = timeline.getNextWindowIndex(i, repeat, player.shuffleModeEnabled)
            if (i == androidx.media3.common.C.INDEX_UNSET || i == start) return out
            out += player.getMediaItemAt(i)
        }
        return out
    }

    private inner class PlayerEvents : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            onCurrentItemChanged(mediaItem)
            refreshFromJellyfin()
            schedulePersist()
            preloader.update()
            saveLyricsForOffline(mediaItem)
            tellWatch()
            container.widgetUpdater.fromService(mediaItem, player.isPlaying, upNextItems())
        }

        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            schedulePersist()
            // The widget's «A continuación» (3.6.35): the queue changed.
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) container.widgetUpdater.fromService(player.currentMediaItem, player.isPlaying, upNextItems())
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) preloader.update()
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) applyNormalization()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            if (shuffleModeEnabled) shuffleWithCurrentFirst()
            schedulePersist()
            applyNormalization()
            container.widgetUpdater.fromService(player.currentMediaItem, player.isPlaying, upNextItems())
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            schedulePersist()
            container.widgetUpdater.fromService(player.currentMediaItem, player.isPlaying, upNextItems())
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            schedulePersist()
            tellWatch()
            container.widgetUpdater.fromService(player.currentMediaItem, isPlaying, upNextItems())
            if (isPlaying) {
                recoveryAttempts = 0
                radioRetries = 0
                container.playerState.setRadioReconnecting(false)
                preloader.update()
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            radioAfterPause(playWhenReady)
            pausedByNoisy = !playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY
            if (pausedByNoisy) pausedByNoisyAt = System.currentTimeMillis()
            // Kalena Connect: the device the headphones go to may carry on with this music.
            if (pausedByNoisy) container.connect.markHeadphonesLeft()
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            equalizer.attach(audioSessionId, container.settings.current)
            container.playerState.updateDiagnostics { it.copy(equalizerActive = equalizer.isActive) }
        }

        override fun onPlayerError(error: PlaybackException) = handleError(error)

        /**
         * A file whose sound this device cannot decode at all (Jorge, 8-dic: «It's ok I'm ok», only
         * in 360 Reality Audio, MPEG-H, on his tablet): the player plays it silent with no error,
         * as it finds no audio track to choose. Then Jellyfin converts it, as for a format error.
         */
        override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
            val audio = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
            if (audio.isEmpty() || audio.any { it.isSelected }) return
            val item = player.currentMediaItem ?: return
            if (Radio.isRadio(item.mediaId) || MediaItems.delivery(item)?.method != DeliveryMethod.ORIGINAL) return
            // No loop: the converted one is marked TRANSCODED (checked above).
            val mimes = audio.flatMap { g -> (0 until g.length).mapNotNull { g.getTrackFormat(it).sampleMimeType } }.distinct()
            val kinds = mimes.joinToString()
            // Only 360 Reality Audio (MPEG-H): Jellyfin's converter cannot read it either (Jorge,
            // 8-dic: asking for it converted went wrong), so it is skipped with the reason.
            if (mimes.isNotEmpty() && mimes.all { it.startsWith("audio/mh") }) {
                soundWatcher.note("⚠ solo trae 360 Reality Audio ($kinds), que este aparato no reproduce: se salta")
                val title = MediaItems.song(item)?.title ?: "la canción"
                container.playerState.notify("«$title» solo está en 360 Reality Audio, que este aparato no puede reproducir. Se ha saltado.")
                skipAfterError()
                return
            }
            soundWatcher.note("⚠ este aparato no sabe reproducir el sonido del archivo ($kinds): se pide convertido a Jellyfin")
            val title = MediaItems.song(item)?.title ?: "la canción"
            container.playerState.notify("Tu dispositivo no puede reproducir el sonido de «$title» tal cual. Se reproduce transcodificado.")
            retryTranscoded(item)
        }

        /** What a radio station says is on now (ICY «StreamTitle», or ID3 in HLS): shown live. */
        override fun onMetadata(metadata: androidx.media3.common.Metadata) {
            val item = player.currentMediaItem ?: return
            if (!Radio.isRadio(item.mediaId)) return
            val live = RadioLive.titleOf(metadata) ?: return
            val index = player.currentMediaItemIndex
            if (index == C.INDEX_UNSET) return
            RadioLive.withLiveTitle(item, live)?.let { player.replaceMediaItem(index, it) }
        }
    }

    private var dipRise: kotlinx.coroutines.Job? = null
    private var dipWatchdog: kotlinx.coroutines.Job? = null

    /**
     * Galaxy's carousel (point 10): going down follows the finger at once; coming back up is a
     * short rise, so the new song never jumps in loud. Without news from the screen for
     * [CarouselDip.WATCHDOG_MS] (Kalena closed mid-drag) it comes back by itself: never left low.
     */
    private fun dipTo(level: Float) {
        val target = level.coerceIn(com.rubengb.kalena.player.audio.CarouselDip.FLOOR, 1f)
        dipRise?.cancel()
        dipWatchdog?.cancel()
        if (target < mixer.dip) {
            mixer.dip = target
        } else if (target > mixer.dip) {
            val from = mixer.dip
            dipRise = scope.launch {
                val steps = 14
                for (i in 1..steps) {
                    kotlinx.coroutines.delay(com.rubengb.kalena.player.audio.CarouselDip.RISE_MS / steps)
                    val t = i / steps.toFloat()
                    mixer.dip = from + (target - from) * (1f - (1f - t) * (1f - t))
                }
            }
        }
        if (target < 1f) {
            dipWatchdog = scope.launch {
                kotlinx.coroutines.delay(com.rubengb.kalena.player.audio.CarouselDip.WATCHDOG_MS)
                dipTo(1f)
            }
        }
    }

    private inner class LibraryCallback : MediaLibrarySession.Callback {

        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                .add(SessionCommand(ACTION_TOGGLE_FAVORITE, Bundle.EMPTY))
                .add(SessionCommand(ACTION_ENQUEUE, Bundle.EMPTY))
                .add(SessionCommand(ACTION_SET_OUTPUT, Bundle.EMPTY))
                .add(SessionCommand(ACTION_MOVE, Bundle.EMPTY))
                .add(SessionCommand(ACTION_REFRESH, Bundle.EMPTY))
                .add(SessionCommand(ACTION_DIP, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == ACTION_TOGGLE_FAVORITE) {
                toggleFavorite()
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            if (customCommand.customAction == ACTION_SET_OUTPUT) {
                setOutputDevice(args.getInt(EXTRA_DEVICE_ID, -1))
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            if (customCommand.customAction == ACTION_MOVE) {
                moveInQueue(args.getInt(ARG_FROM, -1), args.getInt(ARG_TO, -1))
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            if (customCommand.customAction == ACTION_DIP) {
                dipTo(args.getFloat(ARG_LEVEL, 1f))
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            if (customCommand.customAction == ACTION_REFRESH) {
                // A cover or a name just changed from Kalena: what plays shows it at once.
                refreshFromJellyfin()
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            if (customCommand.customAction == ACTION_ENQUEUE) {
                return scope.future {
                    enqueue(args)
                    SessionResult(SessionResult.RESULT_SUCCESS)
                }
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> = scope.future {
            container.streamResolver.resolve(normalize(mediaItems)).toMutableList()
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            val single = mediaItems.singleOrNull()
            val expanded = single?.let { browseTree.expand(it.mediaId) }
            if (expanded != null) {
                val (items, start) = expanded
                MediaSession.MediaItemsWithStartPosition(container.streamResolver.resolve(items), start, C.TIME_UNSET)
            } else {
                MediaSession.MediaItemsWithStartPosition(
                    container.streamResolver.resolve(normalize(mediaItems)),
                    startIndex,
                    startPositionMs,
                )
            }
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            resuming = true
            try {
                val saved = persistence.load()?.takeIf { it.songs.isNotEmpty() } ?: throw UnsupportedOperationException("Nothing to resume")
                val items = container.streamResolver.resolve(persistence.toMediaItems(saved))
                val at = saved.index.coerceIn(0, items.size - 1)
                // Put there by [restoreQueue] a moment before: Media3 is about to put it again.
                if (player.mediaItemCount > 0 && !player.isPlaying) player.clearMediaItems()
                player.shuffleModeEnabled = false
                // Shuffle and repeat too, once the queue is in: so the song playing goes first in the order.
                this@PlaybackService.scope.launch {
                    withTimeoutOrNull(5_000) { while (player.mediaItemCount == 0) delay(20) }
                    resuming = false
                    if (player.currentMediaItem?.mediaId != items[at].mediaId) return@launch
                    player.repeatMode = saved.repeatMode
                    if (saved.shuffle) player.shuffleModeEnabled = true
                }
                MediaSession.MediaItemsWithStartPosition(items, at, saved.positionMs)
            } catch (e: Exception) {
                resuming = false
                throw e
            }
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> = Futures.immediateFuture(LibraryResult.ofItem(browseTree.root(), params))

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            try {
                val children = browseTree.children(parentId)
                LibraryResult.ofItemList(paged(children, page, pageSize), params)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                LibraryResult.ofError<ImmutableList<MediaItem>>(LibraryResult.RESULT_ERROR_IO)
            }
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> = scope.future {
            val songId = mediaId.substringAfterLast('|')
            val song = try {
                container.library.songsByIds(listOf(songId)).firstOrNull()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                null
            }
            if (song != null) LibraryResult.ofItem(MediaItems.fromSong(song), null)
            else LibraryResult.ofError<MediaItem>(LibraryResult.RESULT_ERROR_BAD_VALUE)
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> {
            scope.launch {
                val results = try {
                    browseTree.search(query)
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    emptyList()
                }
                searchResults[query] = results
                session.notifySearchResultChanged(browser, query, results.size, params)
            }
            return Futures.immediateFuture(LibraryResult.ofVoid())
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val results = searchResults[query].orEmpty()
            return Futures.immediateFuture(LibraryResult.ofItemList(paged(results, page, pageSize), params))
        }

        /** Items from Android Auto browse lists carry "ctx|…" ids; strip them to song ids. */
        private fun normalize(items: List<MediaItem>): List<MediaItem> = items.map { item ->
            if (item.mediaId.startsWith("ctx|")) item.buildUpon().setMediaId(item.mediaId.substringAfterLast('|')).build() else item
        }

        private fun <T> paged(list: List<T>, page: Int, pageSize: Int): List<T> {
            if (pageSize <= 0 || pageSize == Int.MAX_VALUE) return list
            val from = (page * pageSize).coerceAtMost(list.size)
            val to = (from + pageSize).coerceAtMost(list.size)
            return list.subList(from, to)
        }
    }

    private fun sessionActivity(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_OPEN_PLAYER, true)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    companion object {
        /** Headphones that come back later than this after leaving do not resume the music. */
        private const val RESUME_WINDOW_MS = 30 * 60_000L
        const val ACTION_TOGGLE_FAVORITE = "sonora.TOGGLE_FAVORITE"
        const val ACTION_ENQUEUE = "sonora.ENQUEUE"
        const val ACTION_SET_OUTPUT = "sonora.SET_OUTPUT"
        /** Moves a song of the queue in the order it plays ([ARG_FROM] to [ARG_TO]), also shuffled. */
        const val ACTION_MOVE = "sonora.MOVE"
        /** The song playing and the next one read again from Jellyfin (a cover changed from Kalena). */
        const val ACTION_REFRESH = "sonora.REFRESH"
        /** Galaxy's carousel: the volume while a cover is dragged ([ARG_LEVEL], 0.2–1). */
        const val ACTION_DIP = "sonora.DIP"
        const val ARG_LEVEL = "level"
        const val ARG_FROM = "from"
        const val ARG_TO = "to"
        const val EXTRA_DEVICE_ID = "device_id"
        const val ARG_SONGS = "songs"
        const val ARG_CONTEXT = "context"
        const val ARG_NEXT = "next"

        private const val RADIO_RETRIES = 5

        private val NETWORK_ERRORS = setOf(
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            PlaybackException.ERROR_CODE_TIMEOUT,
        )

        private val FORMAT_ERRORS = setOf(
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            // FFmpeg failing mid-song (3.6.65): converted by Jellyfin rather than skipped.
            PlaybackException.ERROR_CODE_DECODING_FAILED,
        )
    }
}

/** What happens to the music when Kalena is closed from the recent apps. */
internal object CloseRules {
    /** Android Auto on the phone, and the media centre of a car with Android built in. */
    val CAR_PACKAGES = setOf("com.google.android.projection.gearhead", "com.android.car.media")

    /** Set when Kalena was closed: the Recap, closing with it, does not play the music again. */
    @Volatile var closedByUser = false

    /** Kalena's window was closed (not the widget's little task); unknown counts as Kalena's. */
    fun isKalenaClosed(rootActivity: String?) = rootActivity == null || rootActivity == "com.rubengb.kalena.MainActivity"

    fun keepPlaying(carConnected: Boolean, playing: Boolean) = carConnected && playing
}
