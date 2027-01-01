package com.rubengb.kalena.desktop

import com.sun.jna.Callback
import com.sun.jna.CallbackReference
import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.LongByReference
import com.sun.jna.ptr.PointerByReference
import com.sun.jna.win32.StdCallLibrary
import java.util.UUID
import java.util.concurrent.Executors

/**
 * Windows' media panel (the song over the volume, the lock screen) told by Kalena itself, for its own window
 * (Jorge, 1-ene: «que Kalena y WindLion se fusionen, como si fuera uno solo»). Until now mpv told it, as «an
 * unknown app», with the file's tags («Jennifer Lopez; Pitbull») and a small cover; anything that reads the panel
 * (WindLion's island) got that. Now the panel says it is Kalena (its window: a touch on the island brings Kalena
 * back), with Kalena's names, the album, the cover big, how far the song is (the island's bar, dragging it
 * moves the song), shuffle and repeat; and when Kalena controls another device (Kalena Connect), what plays there.
 *
 * Windows' «System Media Transport Controls» through its WinRT interop for desktop windows
 * (ISystemMediaTransportControlsInterop.GetForWindow), reached with JNA: WinRT is COM underneath. Every call is made
 * on one thread of its own (a multithreaded apartment); Windows' answers (a button, the bar dragged) come on its own
 * threads and go to [handler]. Anything that does not take leaves [ready] false, and mpv tells the panel as before.
 */
object WindowsMedia {
    private val windows = System.getProperty("os.name").orEmpty().startsWith("Windows")

    /** What the panel shows. */
    data class Now(
        val title: String,
        val artist: String,
        val album: String?,
        val cover: String?,
        val playing: Boolean,
        val positionMs: Long,
        val durationMs: Long,
        val shuffle: Boolean,
        /** 0 none, 1 one song, 2 all (Windows' order). */
        val repeat: Int,
        val canPrevious: Boolean,
        val canNext: Boolean,
        /** A radio station: no bar, no shuffle or repeat. */
        val live: Boolean,
    )

    /** What the panel (or the island, the keys, the lock screen) asks. */
    interface Handler {
        fun play()
        fun pause()
        fun stop()
        fun next()
        fun previous()
        fun seek(ms: Long)
        fun shuffle(on: Boolean)
        /** 0 none, 1 one song, 2 all. */
        fun repeat(mode: Int)
    }

    @Volatile var handler: Handler? = null
    /** The panel is Kalena's (mpv must not tell it too). */
    @Volatile var ready = false
        private set

    private val thread = Executors.newSingleThreadExecutor { Thread(it, "kalena-media-panel").apply { isDaemon = true } }
    private var smtc: Pointer? = null
    private var smtc2: Pointer? = null
    private var updater: Pointer? = null
    private var music: Pointer? = null
    private var music2: Pointer? = null
    private var uriFactory: Pointer? = null
    private var streams: Pointer? = null
    private var last: Now? = null
    private var lastCover: String? = null
    // Windows keeps what it is given: the handlers and their tables live as long as Kalena.
    private val kept = mutableListOf<Any>()

    @Suppress("FunctionName")
    private interface Combase : StdCallLibrary {
        fun RoInitialize(type: Int): Int
        fun RoGetActivationFactory(classId: Pointer, iid: Pointer, factory: PointerByReference): Int
        fun RoActivateInstance(classId: Pointer, instance: PointerByReference): Int
        fun WindowsCreateString(text: WString, length: Int, out: PointerByReference): Int
        fun WindowsDeleteString(text: Pointer?): Int
    }

    private val combase by lazy { if (!windows) null else runCatching { Native.load("combase", Combase::class.java) }.getOrNull() }

    /**
     * Whether this Windows can give the panel to Kalena (asked before the window exists, to start mpv without it).
     */
    fun available(): Boolean {
        if (!windows) return false
        availableCache?.let { return it }
        return runCatching {
            thread.submit<Boolean> {
                val api = combase ?: return@submit false
                api.RoInitialize(RO_INIT_MULTITHREADED)
                factory(api, "Windows.Media.SystemMediaTransportControls", IID_SMTC_INTEROP)?.let { release(it); true } ?: false
            }.get(3, java.util.concurrent.TimeUnit.SECONDS)
        }.getOrDefault(false).also { availableCache = it }
    }
    @Volatile private var availableCache: Boolean? = null

    /** For the tests on Windows: which of Windows' pieces answer with the ids written here. */
    internal fun selfCheck(): Map<String, Boolean> = runCatching {
        thread.submit<Map<String, Boolean>> {
            val api = combase ?: return@submit emptyMap()
            api.RoInitialize(RO_INIT_MULTITHREADED)
            fun has(c: String, iid: String) = factory(api, c, iid)?.let { release(it); true } ?: false
            val name = hstring(api, "Windows.Media.SystemMediaTransportControlsTimelineProperties")
            val made = PointerByReference()
            val timeline = name != null && api.RoActivateInstance(name, made) == 0 && made.value != null &&
                (query(made.value, IID_TIMELINE)?.let { release(it); true } ?: false)
            name?.let { api.WindowsDeleteString(it) }
            made.value?.let { release(it) }
            mapOf(
                "interop" to has("Windows.Media.SystemMediaTransportControls", IID_SMTC_INTEROP),
                "uri" to has("Windows.Foundation.Uri", IID_URI_FACTORY),
                "streams" to has("Windows.Storage.Streams.RandomAccessStreamReference", IID_STREAM_REFERENCE_STATICS),
                "timeline" to timeline,
            )
        }.get()
    }.getOrDefault(emptyMap())

    /**
     * Takes the panel for Kalena's window [hwnd]. Blocks until it is done (a fraction of a second); true when the
     * panel is Kalena's from now on.
     */
    fun install(hwnd: WinDef.HWND): Boolean {
        if (!windows || ready) return ready
        tried?.let { return it }
        val ok = runCatching { thread.submit<Boolean> { runCatching { setUp(hwnd) }.getOrDefault(false) }.get(3, java.util.concurrent.TimeUnit.SECONDS) }.getOrDefault(false)
        tried = ok
        if (ok) pending?.let { p -> thread.execute { runCatching { tell(p) } } }
        return ok
    }

    /** Tells the panel what plays now (null: nothing). */
    fun show(now: Now?) {
        pending = now
        if (!ready) return
        thread.execute { runCatching { tell(now) } }
    }

    /** The last asked before the panel was ready: told as soon as it is. */
    @Volatile private var pending: Now? = null
    /** [install] already tried (its result), so it is not asked again. */
    @Volatile private var tried: Boolean? = null

    private fun setUp(hwnd: WinDef.HWND): Boolean {
        val api = combase ?: return false
        api.RoInitialize(RO_INIT_MULTITHREADED)
        val interop = factory(api, "Windows.Media.SystemMediaTransportControls", IID_SMTC_INTEROP) ?: return false
        val out = PointerByReference()
        // ISystemMediaTransportControlsInterop::GetForWindow (after IInspectable's six).
        if (call(interop, 6, hwnd.pointer, guid(IID_SMTC), out) != 0 || out.value == null) { release(interop); return false }
        release(interop)
        val s = out.value
        val s2 = query(s, IID_SMTC2)
        val up = PointerByReference()
        if (call(s, SMTC_GET_DISPLAY_UPDATER, up) != 0 || up.value == null) { s2?.let { release(it) }; release(s); return false }
        val u = up.value
        smtc = s; smtc2 = s2; updater = u
        musicNow()
        uriFactory = factory(api, "Windows.Foundation.Uri", IID_URI_FACTORY)
        streams = factory(api, "Windows.Storage.Streams.RandomAccessStreamReference", IID_STREAM_REFERENCE_STATICS)
        call(s, SMTC_PUT_IS_ENABLED, 1)
        call(s, SMTC_PUT_IS_PLAY_ENABLED, 1)
        call(s, SMTC_PUT_IS_PAUSE_ENABLED, 1)
        call(s, SMTC_PUT_IS_STOP_ENABLED, 1)
        listen(s, SMTC_ADD_BUTTON_PRESSED) { args ->
            val b = IntByReference()
            if (call(args, 6, b) == 0) when (b.value) {
                BUTTON_PLAY -> handler?.play()
                BUTTON_PAUSE -> handler?.pause()
                BUTTON_STOP -> handler?.stop()
                BUTTON_NEXT -> handler?.next()
                BUTTON_PREVIOUS -> handler?.previous()
            }
        }
        if (s2 != null) {
            listen(s2, SMTC2_ADD_POSITION_REQUESTED) { args ->
                val t = LongByReference()
                if (call(args, 6, t) == 0) handler?.seek(t.value / TICKS_PER_MS)
            }
            listen(s2, SMTC2_ADD_SHUFFLE_REQUESTED) { args ->
                val v = IntByReference(0)
                if (call(args, 6, v) == 0) handler?.shuffle(v.value and 0xFF != 0)
            }
            listen(s2, SMTC2_ADD_REPEAT_REQUESTED) { args ->
                val v = IntByReference()
                if (call(args, 6, v) == 0) handler?.repeat(v.value)
            }
        }
        call(u, DU_PUT_TYPE, TYPE_MUSIC)
        call(u, DU_UPDATE)
        ready = true
        return true
    }

    private fun tell(now: Now?) {
        val s = smtc ?: return
        val u = updater ?: return
        if (now == null) {
            call(s, SMTC_PUT_PLAYBACK_STATUS, STATUS_CLOSED)
            call(u, DU_CLEAR_ALL)
            call(u, DU_UPDATE)
            last = null; lastCover = null
            return
        }
        val before = last
        last = now
        call(s, SMTC_PUT_PLAYBACK_STATUS, if (now.playing) STATUS_PLAYING else STATUS_PAUSED)
        if (before?.canPrevious != now.canPrevious) call(s, SMTC_PUT_IS_PREVIOUS_ENABLED, if (now.canPrevious) 1 else 0)
        if (before?.canNext != now.canNext) call(s, SMTC_PUT_IS_NEXT_ENABLED, if (now.canNext) 1 else 0)
        val words = before == null || before.title != now.title || before.artist != now.artist || before.album != now.album || now.cover != lastCover
        if (words) {
            call(u, DU_PUT_TYPE, TYPE_MUSIC)
            musicNow()
            music?.let { m ->
                text(m, MUSIC_PUT_TITLE, now.title)
                text(m, MUSIC_PUT_ARTIST, now.artist)
                text(m, MUSIC_PUT_ALBUM_ARTIST, now.artist)
            }
            music2?.let { m -> text(m, MUSIC2_PUT_ALBUM_TITLE, now.album.orEmpty()) }
            if (now.cover != lastCover) {
                lastCover = now.cover
                val pic = now.cover?.let { picture(it) }
                call(u, DU_PUT_THUMBNAIL, pic)
                pic?.let { release(it) }
            }
            call(u, DU_UPDATE)
        }
        smtc2?.let { s2 ->
            val sh = now.shuffle && !now.live
            val rp = if (now.live) 0 else now.repeat
            if (before == null || (before.shuffle && !before.live) != sh) call(s2, SMTC2_PUT_SHUFFLE, if (sh) 1 else 0)
            if (before == null || (if (before.live) 0 else before.repeat) != rp) call(s2, SMTC2_PUT_REPEAT, rp)
            timeline(s2, now)
        }
    }

    /** The display updater's music properties, asked again after each «type» (Windows may give a new object after ClearAll). */
    private fun musicNow() {
        val u = updater ?: return
        val mp = PointerByReference()
        if (call(u, DU_GET_MUSIC_PROPERTIES, mp) != 0 || mp.value == null) return
        music?.let { release(it) }; music2?.let { release(it) }
        music = mp.value
        music2 = query(mp.value, IID_MUSIC2)
    }

    /** How far the song is, for the island's bar (a radio: none). */
    private fun timeline(s2: Pointer, now: Now) {
        val api = combase ?: return
        val name = hstring(api, "Windows.Media.SystemMediaTransportControlsTimelineProperties") ?: return
        val made = PointerByReference()
        val hr = api.RoActivateInstance(name, made)
        api.WindowsDeleteString(name)
        if (hr != 0 || made.value == null) return
        val t = query(made.value, IID_TIMELINE)
        release(made.value)
        t ?: return
        val end = if (now.live) 0L else now.durationMs.coerceAtLeast(0) * TICKS_PER_MS
        val at = if (now.live) 0L else now.positionMs.coerceIn(0, now.durationMs.coerceAtLeast(0)) * TICKS_PER_MS
        call(t, TL_PUT_START, 0L)
        call(t, TL_PUT_END, end)
        call(t, TL_PUT_MIN_SEEK, 0L)
        call(t, TL_PUT_MAX_SEEK, end)
        call(t, TL_PUT_POSITION, at)
        call(s2, SMTC2_UPDATE_TIMELINE, t)
        release(t)
    }

    /** A RandomAccessStreamReference for the picture at [url] (Windows fetches it); null if it cannot. */
    private fun picture(url: String): Pointer? {
        val api = combase ?: return null
        val f = uriFactory ?: return null
        val st = streams ?: return null
        val h = hstring(api, url) ?: return null
        val uri = PointerByReference()
        val hr = call(f, 6, h, uri)
        api.WindowsDeleteString(h)
        if (hr != 0 || uri.value == null) return null
        val ref = PointerByReference()
        val ok = call(st, 7, uri.value, ref) == 0
        release(uri.value)
        return if (ok) ref.value else null
    }

    private fun text(obj: Pointer, index: Int, value: String) {
        val api = combase ?: return
        val h = hstring(api, value)
        call(obj, index, h)
        api.WindowsDeleteString(h)
    }

    private fun hstring(api: Combase, value: String): Pointer? {
        if (value.isEmpty()) return null
        val out = PointerByReference()
        return if (api.WindowsCreateString(WString(value), value.length, out) == 0) out.value else null
    }

    private fun factory(api: Combase, className: String, iid: String): Pointer? {
        val name = hstring(api, className) ?: return null
        val out = PointerByReference()
        val hr = api.RoGetActivationFactory(name, guid(iid), out)
        api.WindowsDeleteString(name)
        return if (hr == 0) out.value else null
    }

    private fun query(obj: Pointer, iid: String): Pointer? {
        val out = PointerByReference()
        return if (call(obj, 0, guid(iid), out) == 0) out.value else null
    }

    private fun release(obj: Pointer) { runCatching { call(obj, 2) } }

    private fun call(obj: Pointer, index: Int, vararg args: Any?): Int {
        val table = obj.getPointer(0)
        val f = Function.getFunction(table.getPointer(index.toLong() * Native.POINTER_SIZE), Function.ALT_CONVENTION)
        return f.invokeInt(arrayOf(obj, *args))
    }

    // --- A TypedEventHandler of our own: IUnknown's three and Invoke(sender, args). ---

    private interface QueryFn : Callback { fun invoke(self: Pointer, iid: Pointer, out: PointerByReference): Int }
    private interface CountFn : Callback { fun invoke(self: Pointer): Int }
    private interface InvokeFn : Callback { fun invoke(self: Pointer, sender: Pointer?, args: Pointer?): Int }

    /** Registers [onEvent] with the event added by method [addIndex] of [source]. */
    private fun listen(source: Pointer, addIndex: Int, onEvent: (Pointer) -> Unit) {
        val query = object : QueryFn {
            override fun invoke(self: Pointer, iid: Pointer, out: PointerByReference): Int {
                val asked = iid.getByteArray(0, 16)
                // Not marshalled nor weakly referenced; anything else (IUnknown, IAgileObject, the handler's own
                // interface, whose id Windows works out from its parameters) is this object.
                if (NOT_THESE.any { it.contentEquals(asked) }) { out.value = null; return E_NOINTERFACE }
                out.value = self
                return 0
            }
        }
        val count = object : CountFn { override fun invoke(self: Pointer): Int = 1 }
        val invoke = object : InvokeFn {
            override fun invoke(self: Pointer, sender: Pointer?, args: Pointer?): Int {
                if (args != null) runCatching { onEvent(args) }
                return 0
            }
        }
        val table = Memory(4L * Native.POINTER_SIZE)
        listOf<Callback>(query, count, count, invoke).forEachIndexed { i, cb -> table.setPointer(i.toLong() * Native.POINTER_SIZE, CallbackReference.getFunctionPointer(cb)) }
        val obj = Memory(Native.POINTER_SIZE.toLong()).apply { setPointer(0, table) }
        kept.addAll(listOf(query, count, invoke, table, obj))
        val token = Memory(8)
        call(source, addIndex, obj, token)
    }

    /** A GUID as Windows keeps it in memory. */
    private fun guid(text: String): Memory = Memory(16).apply { write(0, guidBytes(text), 0, 16) }

    private fun guidBytes(text: String): ByteArray {
        val u = UUID.fromString(text)
        val msb = u.mostSignificantBits
        val lsb = u.leastSignificantBits
        val b = ByteArray(16)
        val d1 = (msb ushr 32).toInt()
        for (i in 0 until 4) b[i] = (d1 ushr (8 * i) and 0xFF).toByte()
        val d2 = (msb ushr 16 and 0xFFFF).toInt()
        b[4] = (d2 and 0xFF).toByte(); b[5] = (d2 ushr 8).toByte()
        val d3 = (msb and 0xFFFF).toInt()
        b[6] = (d3 and 0xFF).toByte(); b[7] = (d3 ushr 8).toByte()
        for (i in 0 until 8) b[8 + i] = (lsb ushr (56 - 8 * i) and 0xFF).toByte()
        return b
    }

    private val NOT_THESE = listOf(
        "00000003-0000-0000-C000-000000000046", // IMarshal
        "00000038-0000-0000-C000-000000000046", // IWeakReferenceSource
        "AF86E2E0-B12D-4C6A-9C5A-D7AA65101E90", // IInspectable (a delegate is not)
    ).map { guidBytes(it) }

    private const val RO_INIT_MULTITHREADED = 1
    private const val E_NOINTERFACE = 0x80004002.toInt()
    private const val TICKS_PER_MS = 10_000L

    private const val IID_SMTC_INTEROP = "ddb0472d-c911-4a1f-86d9-dc3d71a95f5a"
    private const val IID_SMTC = "99fa3ff4-1742-42a6-902e-087d41f965ec"
    private const val IID_SMTC2 = "ea98d2f6-7f3c-4af2-a586-72889808efb1"
    private const val IID_MUSIC2 = "00368462-97d3-44b9-b00f-008afcefaf18"
    private const val IID_TIMELINE = "5125316a-c3a2-475b-8507-93534dc88f15"
    private const val IID_URI_FACTORY = "44a9796f-723e-4fdf-a218-033e75b0c084"
    private const val IID_STREAM_REFERENCE_STATICS = "857309dc-3fbf-4e7d-986f-ef3b1a07a964"

    // ISystemMediaTransportControls (after IInspectable's six).
    private const val SMTC_PUT_PLAYBACK_STATUS = 7
    private const val SMTC_GET_DISPLAY_UPDATER = 8
    private const val SMTC_PUT_IS_ENABLED = 11
    private const val SMTC_PUT_IS_PLAY_ENABLED = 13
    private const val SMTC_PUT_IS_STOP_ENABLED = 15
    private const val SMTC_PUT_IS_PAUSE_ENABLED = 17
    private const val SMTC_PUT_IS_PREVIOUS_ENABLED = 25
    private const val SMTC_PUT_IS_NEXT_ENABLED = 27
    private const val SMTC_ADD_BUTTON_PRESSED = 32
    // ISystemMediaTransportControls2.
    private const val SMTC2_PUT_REPEAT = 7
    private const val SMTC2_PUT_SHUFFLE = 9
    private const val SMTC2_UPDATE_TIMELINE = 12
    private const val SMTC2_ADD_POSITION_REQUESTED = 13
    private const val SMTC2_ADD_SHUFFLE_REQUESTED = 17
    private const val SMTC2_ADD_REPEAT_REQUESTED = 19
    // ISystemMediaTransportControlsDisplayUpdater.
    private const val DU_PUT_TYPE = 7
    private const val DU_PUT_THUMBNAIL = 11
    private const val DU_GET_MUSIC_PROPERTIES = 12
    private const val DU_CLEAR_ALL = 16
    private const val DU_UPDATE = 17
    // IMusicDisplayProperties / 2.
    private const val MUSIC_PUT_TITLE = 7
    private const val MUSIC_PUT_ALBUM_ARTIST = 9
    private const val MUSIC_PUT_ARTIST = 11
    private const val MUSIC2_PUT_ALBUM_TITLE = 7
    // ISystemMediaTransportControlsTimelineProperties.
    private const val TL_PUT_START = 7
    private const val TL_PUT_END = 9
    private const val TL_PUT_MIN_SEEK = 11
    private const val TL_PUT_MAX_SEEK = 13
    private const val TL_PUT_POSITION = 15

    private const val STATUS_CLOSED = 0
    private const val STATUS_PLAYING = 3
    private const val STATUS_PAUSED = 4
    private const val TYPE_MUSIC = 1
    private const val BUTTON_PLAY = 0
    private const val BUTTON_PAUSE = 1
    private const val BUTTON_STOP = 2
    private const val BUTTON_NEXT = 6
    private const val BUTTON_PREVIOUS = 7
}
