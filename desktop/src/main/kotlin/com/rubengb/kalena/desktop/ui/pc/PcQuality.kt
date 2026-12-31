package com.rubengb.kalena.desktop.ui.pc

import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.data.Song
import com.rubengb.kalena.desktop.data.clock
import com.rubengb.kalena.desktop.ui.Cover
import com.rubengb.kalena.domain.model.AudioQualityFormatter
import com.rubengb.kalena.domain.model.DeliveryMethod
import com.rubengb.kalena.domain.model.FileAudioInfo
import com.rubengb.kalena.domain.model.SpatialFormat
import com.rubengb.kalena.domain.model.StreamDelivery
import java.util.Locale

/*
 * What a song's file is (Rubén, 29-dic: «falta lo de Dolby Atmos… cosas de información que sí tengo en móvil y
 * tablet»): the tag with its logo in the player and the albums, and all of it in «Información». The words and the
 * rules are the phone's own (AudioQualityFormatter, one file for both).
 */

/** What Kalena asks Jellyfin for here: the file as it is, or its AAC (Ajustes → Sonido → Calidad). */
private fun delivery(app: AppState): StreamDelivery? =
    com.rubengb.kalena.desktop.data.StreamQuality.entries.firstOrNull { it.name == app.prefs.streamQuality }?.bitrate?.let { StreamDelivery(DeliveryMethod.TRANSCODED, it) }

/** The tag of [song]: Dolby Atmos and Hi-Res with their logos, «Lossless», or its format. A click opens «Información». */
@Composable
internal fun QualityTag(app: AppState, song: Song, light: Boolean = false) {
    LaunchedEffect(song.id) { app.pc.askFiles(listOf(song)) }
    val file = app.pc.files[song.id]?.file ?: return
    Tag(file, delivery(app), light) { app.pc.info = song }
}

@Composable
private fun Tag(file: FileAudioInfo, how: StreamDelivery?, light: Boolean = false, onClick: () -> Unit) {
    val tag = AudioQualityFormatter.tagText(file, how) ?: return
    val atmos = tag == AudioQualityFormatter.DOLBY_ATMOS
    val r360 = tag == AudioQualityFormatter.REALITY_360
    val hiRes = !atmos && !r360 && AudioQualityFormatter.tagIsHiRes(file, how)
    val lossless = !atmos && !r360 && !hiRes && AudioQualityFormatter.tagChip(file, how) == null
    val label = if (lossless) "Lossless" else tag
    Pill(if (atmos) null else label, "Calidad: " + (if (hiRes) "Hi-Res Audio, " else "") + label, light, onClick) { ink ->
        when {
            // (Centred on its letters: the tail of the «y» hangs below them.)
            atmos -> Icon(painterResource("kalena/ic_dolby_atmos.xml"), null, Modifier.offset(y = 11.dp * (124f / 537f) / 2).height(11.dp).width(11.dp * (3778f / 537f)), ink)
            r360 -> Icon(painterResource("kalena/ic_360_reality_audio.xml"), null, Modifier.size(15.dp), ink)
            hiRes -> Icon(painterResource("kalena/ic_hires_audio.png"), null, Modifier.size(16.dp), ink)
            lossless -> I(Icons.Rounded.GraphicEq, 16, ink)
        }
    }
}

@Composable
private fun Pill(text: String?, says: String, light: Boolean, onClick: () -> Unit, lead: @Composable (Color) -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    val ink = if (light) Color.White else S.onSurface
    Row(
        Modifier.height(26.dp).clip(RoundedCornerShape(8.dp)).background(if (light) Color.White.copy(alpha = 0.14f) else S.surfaceContainerHighest).background(if (hover) Color.White.copy(alpha = 0.09f) else Color.Transparent)
            .hoverable(source).tap(says, source = source, onClick = onClick).semantics { contentDescription = says }.padding(horizontal = 10.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) { lead(ink); if (text != null) T(text, 12, FontWeight.SemiBold, ink) }
}

/** An album's: one song's tag when all are alike, «Calidad mixta» if not (a click: each song's), and Atmos when some are. */
@Composable
internal fun AlbumQualityTags(app: AppState, songs: List<Song>) {
    val files = songs.map { app.pc.files[it.id]?.file }
    val known = files.filterNotNull()
    if (known.isEmpty() || songs.any { it.id !in app.pc.files }) return
    val alike = known.size == songs.size && known.mapNotNull { AudioQualityFormatter.compactLabel(it, null) }.distinct().size == 1
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (alike) Tag(known.first(), null) { app.pc.info = songs.first() }
        else {
            Pill("Calidad mixta", "Calidad mixta: ver la de cada canción", false, { app.pc.mixed = songs }) { I(Icons.Rounded.Layers, 15, it) }
            known.firstOrNull { it.spatial == SpatialFormat.DOLBY_ATMOS }?.let { Tag(it, null) { app.pc.mixed = songs } }
        }
    }
}

/** «Calidad mixta»: each song with its own. */
@Composable
internal fun BoxScope.MixedQuality(app: AppState, songs: List<Song>) = Column(Modifier.align(Alignment.Center).padding(start = 12.dp, end = 12.dp, top = 54.dp, bottom = 12.dp).sheet(app, 560.dp).padding(22.dp)) {
    T("Calidad mixta", 20, FontWeight.ExtraBold); T("Las canciones de este álbum no son todas iguales.", 13, c = S.onSurfaceVariant)
    Spacer(Modifier.height(12.dp))
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        songs.forEachIndexed { i, s ->
            Row(Modifier.fillMaxWidth().height(38.dp), verticalAlignment = Alignment.CenterVertically) {
                T("${s.track ?: (i + 1)}", 13, c = S.onSurfaceVariant, m = Modifier.width(30.dp)); T(s.title, 13, FontWeight.SemiBold, m = Modifier.weight(1f)); Spacer(Modifier.width(14.dp))
                app.pc.files[s.id]?.file?.let { f -> Tag(f, null) { app.pc.mixed = null; app.pc.info = s } } ?: T("Sin datos", 12, c = S.onSurfaceVariant)
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.End) { Btn(null, "Cerrar", true) { app.pc.mixed = null } }
}

/** «Información»: the song at the left and its file at the right, all that the phone says of them. */
@Composable
internal fun BoxScope.SongInfo(app: AppState, s: Song) = Column(Modifier.align(Alignment.Center).padding(start = 12.dp, end = 12.dp, top = 54.dp, bottom = 12.dp).sheet(app, 780.dp).padding(24.dp)) {
    LaunchedEffect(s.id) { app.pc.askFiles(listOf(s)) }
    val known = app.pc.files[s.id]
    val file = known?.file
    Row(verticalAlignment = Alignment.CenterVertically) {
        Cover(app.images, s.art, 256, Modifier.size(84.dp), RoundedCornerShape(12.dp)); Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) { T(s.title, 22, FontWeight.ExtraBold, lines = 2); T(s.artistLine, 14, c = S.onSurfaceVariant, lines = 2) }
        if (file != null) { Spacer(Modifier.width(14.dp)); Tag(file, null) {} }
    }
    Spacer(Modifier.height(20.dp))
    Row(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(32.dp)) {
        Column(Modifier.weight(1f)) {
            Part("Detalles")
            Line("Álbum", s.album); Line("Año", s.year?.toString())
            Line("Pista", s.track?.let { t -> if ((s.disc ?: 1) > 1) "$t (disco ${s.disc})" else "$t" })
            Line("Duración", clock(s.durationMs)); Line("Género", (known?.genres?.ifEmpty { null } ?: listOfNotNull(s.genre)).take(3).joinToString(", "))
            Line("Añadida", dayText(s.added)); Line("Reproducciones", "${s.plays}"); Line("Última vez", dayText(s.lastPlayed))
            Line("Ganancia de pista", known?.trackGain?.let { String.format(Locale.US, "%+.2f dB", it) }); Line("Ganancia de álbum", known?.albumGain?.let { String.format(Locale.US, "%+.2f dB", it) })
        }
        Column(Modifier.weight(1f)) {
            Part("Archivo")
            if (file == null) T(if (known == null && app.pc.filesProblem) "No se ha podido leer. Comprueba la conexión con Jellyfin." else if (known == null) "Leyendo…" else "Jellyfin no ha dado información técnica de este archivo.", 13, c = S.onSurfaceVariant, lines = 3)
            else FileLines(app, file)
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 18.dp), Arrangement.End) { Btn(null, "Cerrar", true) { app.pc.info = null } }
}

@Composable
private fun FileLines(app: AppState, f: FileAudioInfo) {
    val q = AudioQualityFormatter
    Line("Códec", q.codecName(f.codec, f.container)); Line("Contenedor", f.container?.uppercase(Locale.ROOT)); Line("Perfil", f.profile)
    Line("Muestreo", f.sampleRate?.let(q::formatSampleRate)); Line("Profundidad", f.bitDepth?.let { "$it bits" }); Line("Bitrate", f.bitrate?.let(q::formatBitrate))
    Line("Canales", q.channelsLabel(f.channels, f.channelLayout))
    Line("Sin pérdida", when (q.isLossless(f.codec)) { true -> "Sí"; false -> "No"; null -> null }); Line("Hi-Res", if (q.isHiRes(f)) "Sí" else "No")
    Line("Formato inmersivo", when (f.spatial) { SpatialFormat.DOLBY_ATMOS -> "Dolby Atmos"; SpatialFormat.DTS_X -> "DTS:X"; SpatialFormat.REALITY_360 -> "360 Reality Audio"; SpatialFormat.NONE -> if ((f.channels ?: 0) > 2) "Multicanal, sin Atmos" else "No" })
    if (f.audioStreams > 1) Line("Pistas de audio", "${f.audioStreams} en el archivo")
    Line("Tamaño", f.sizeBytes?.let { String.format(Locale.US, "%.1f MB", it / 1_048_576.0) })
    // Said as it is: what reaches the speakers of the computer (Mpv: --audio-channels=stereo).
    val how = delivery(app)
    Line("Aquí suena", if (how != null) listOfNotNull("AAC", how.transcodeBitrate?.let(q::formatBitrate)).joinToString(" · ") else if (f.spatial != SpatialFormat.NONE || (f.channels ?: 0) > 2) "Mezclado en estéreo" else "Tal como es el archivo")
}

@Composable
private fun Part(t: String) = T(t, 14, FontWeight.Bold, S.primary, Modifier.padding(bottom = 6.dp))

@Composable
private fun Line(k: String, v: String?) {
    if (!v.isNullOrBlank()) Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) { T(k, 13, c = S.onSurfaceVariant, m = Modifier.width(128.dp)); T(v, 13, m = Modifier.weight(1f), lines = 3) }
}
