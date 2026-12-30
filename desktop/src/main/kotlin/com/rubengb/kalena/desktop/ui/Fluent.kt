package com.rubengb.kalena.desktop.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.SystemFont
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.BuildInfo
import com.rubengb.kalena.desktop.UpdateState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Windows 11's own look (Fluent, dark) for what is Windows' business in Kalena: its updater. It
 * does not follow Galaxy or Material nor anything of the phone: Segoe UI Variable, Windows'
 * accent colour, its buttons, its bar of progress, its «InfoBar» and its Windows Update page.
 */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
object Fluent {
    val text = Color.White
    val textSecondary = Color(0xFFC5C5C5)
    val textTertiary = Color(0xFF9E9E9E)
    /** (Material: its own container, as the rest of its window.) */
    val card: Color get() = if (material != null) Color(0xFF191919) else Color(0xFF2B2B2B)
    val cardStroke = Color(0x0DFFFFFF)
    val control = Color(0x0FFFFFFF)
    val controlHover = Color(0x15FFFFFF)
    val controlPressed = Color(0x08FFFFFF)
    val controlStroke = Color(0x12FFFFFF)
    val track = Color(0x8BFFFFFF)
    val success = Color(0xFF6CCB5F)
    val critical = Color(0xFFFF99A4)
    val criticalBackground = Color(0xFF442726)

    /** The accent the user chose in Windows (its lighter tone, as Windows uses it on dark). */
    private val windowsAccent: Color by lazy { WindowsAccent.light2() ?: Color(0xFF60CDFF) }
    /** Material's accent (the cover's), set by [KalenaTheme] as it draws; null in Galaxy: Windows' own. */
    @Volatile internal var material: Color? = null
    val accent: Color get() = material ?: windowsAccent
    val onAccent = Color.Black

    val font: FontFamily by lazy {
        if (!hasFamily("Segoe UI Variable Text")) FontFamily.Default
        else FontFamily(
            SystemFont("Segoe UI Variable Text", FontWeight.Normal),
            SystemFont("Segoe UI Variable Text", FontWeight.SemiBold),
        )
    }

    /** Windows 11's icons (Segoe Fluent Icons), or Windows 10's (Segoe MDL2 Assets). */
    val iconFont: FontFamily? by lazy {
        listOf("Segoe Fluent Icons", "Segoe MDL2 Assets").firstOrNull(::hasFamily)?.let { FontFamily(SystemFont(it)) }
    }

    private fun hasFamily(name: String) = runCatching { org.jetbrains.skia.FontMgr.default.matchFamily(name).count() > 0 }.getOrDefault(false)

    /**
     * The letters of what is drawn now: Material's (Bricolage Grotesque) in Material, Windows' in Galaxy
     * (one distribution for both, 23-nov). Set by [KalenaTheme] as it draws; the window starts over
     * when the style changes, so every text takes the new one.
     */
    @Volatile internal var override: FontFamily? = null

    fun style(size: Int, weight: FontWeight = FontWeight.Normal, color: Color = text) =
        TextStyle(fontFamily = override ?: font, fontSize = size.sp, fontWeight = weight, color = color, lineHeight = (size * 1.4f).sp)

    // Segoe Fluent Icons' glyphs.
    const val SYNC = ""
    const val CHECK = ""
    const val INFO = ""
    const val DOWNLOAD = ""
    const val ERROR = ""
    const val CLOSE = ""
}

/** Windows' accent palette (HKCU\…\Explorer\Accent → AccentPalette: 8 colours, light to dark). */
private object WindowsAccent {
    fun light2(): Color? {
        if (!System.getProperty("os.name").orEmpty().startsWith("Windows")) return null
        return runCatching {
            val p = com.sun.jna.platform.win32.Advapi32Util.registryGetBinaryValue(
                com.sun.jna.platform.win32.WinReg.HKEY_CURRENT_USER,
                "Software\\Microsoft\\Windows\\CurrentVersion\\Explorer\\Accent", "AccentPalette",
            )
            if (p.size < 8) null else Color(p[4].toInt() and 0xFF, p[5].toInt() and 0xFF, p[6].toInt() and 0xFF)
        }.getOrNull()
    }
}

@Composable
fun FluentIcon(glyph: String, fallback: ImageVector, tint: Color, size: Dp = 16.dp, modifier: Modifier = Modifier) {
    val family = Fluent.iconFont
    if (family != null) {
        Box(modifier.size(size), contentAlignment = Alignment.Center) {
            Text(glyph, style = TextStyle(fontFamily = family, fontSize = (size.value * 0.95f).sp, color = tint, lineHeight = size.value.sp))
        }
    } else {
        Icon(fallback, null, tint = tint, modifier = modifier.size(size))
    }
}

/** A Windows button: [accent] filled with the accent colour (the main action), else the standard one. */
@Composable
fun FluentButton(label: String, onClick: () -> Unit, accent: Boolean = false, enabled: Boolean = true, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val pressed by source.collectIsPressedAsState()
    val corner = RoundedCornerShape(if (LocalLook.current.scheme != null) 9.dp else 4.dp)
    val fill = when {
        !enabled -> if (accent) Color(0x29FFFFFF) else Color(0x0AFFFFFF)
        accent -> LocalLook.current.highlight.copy(alpha = if (pressed) 0.8f else if (hovered) 0.9f else 1f)
        pressed -> Fluent.controlPressed
        hovered -> Fluent.controlHover
        else -> Fluent.control
    }
    val textColour = when {
        !enabled -> Color(0x5DFFFFFF)
        accent -> Fluent.onAccent.copy(alpha = if (pressed) 0.6f else 1f)
        pressed -> Fluent.textSecondary
        else -> Fluent.text
    }
    Box(
        modifier.heightIn(min = 32.dp).widthIn(min = 96.dp).clip(corner).background(fill)
            .then(if (accent) Modifier else Modifier.border(1.dp, Fluent.controlStroke, corner))
            .hoverable(source)
            .then(if (enabled) Modifier.clickable(source, null, onClickLabel = label, onClick = onClick).pointerHoverIcon(PointerIcon.Default) else Modifier)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = Fluent.style(14, color = textColour))
    }
}

/** Windows' bar of progress: a thin line and the accent over it; moving back and forth while unknown. */
@Composable
fun FluentProgress(fraction: Float?, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth().height(3.dp), contentAlignment = Alignment.CenterStart) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Fluent.track, RoundedCornerShape(1.dp)))
        if (fraction != null) {
            Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(1.5.dp)).background(Fluent.accent))
        } else {
            val width = maxWidth
            val t by rememberInfiniteTransition().animateFloat(-0.4f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart))
            Box(Modifier.offset(x = width * t).width(width * 0.4f).fillMaxHeight().clip(RoundedCornerShape(1.5.dp)).background(Fluent.accent))
        }
    }
}

/** Windows' card of a settings page. */
@Composable
private fun FluentCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(if (LocalLook.current.scheme != null) 16.dp else 8.dp)
    Box(modifier.fillMaxWidth().clip(shape).background(Fluent.card).border(1.dp, Fluent.cardStroke, shape)) { content() }
}

/**
 * The bar at the top of the window when there is a newer Kalena (Windows' «InfoBar»): what there
 * is, the button for the next step and ✕ to leave it for later.
 */
@Composable
fun UpdateInfoBar(app: AppState, modifier: Modifier = Modifier) {
    val u = app.update
    val info = when (u) {
        is UpdateState.Available -> u.info
        is UpdateState.Downloading -> u.info
        is UpdateState.Ready -> u.info
        is UpdateState.Failed -> u.info
        else -> null
    }
    if (info == null || app.updateBarHidden) return
    val failed = u is UpdateState.Failed
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(if (LocalLook.current.scheme != null) 12.dp else 4.dp))
            .background(if (failed) Fluent.criticalBackground else Fluent.card)
            .border(1.dp, Fluent.cardStroke, RoundedCornerShape(if (LocalLook.current.scheme != null) 12.dp else 4.dp))
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(16.dp).clip(CircleShape).background(if (failed) Fluent.critical else Fluent.accent), contentAlignment = Alignment.Center) {
            Text(if (failed) "!" else "i", style = Fluent.style(11, FontWeight.SemiBold, Color.Black).copy(lineHeight = 12.sp))
        }
        Spacer(Modifier.width(12.dp))
        // Its name opens «Actualizaciones» (Windows list 3, point 1).
        Text(
            when (u) {
                is UpdateState.Downloading -> "Descargando la actualización"
                is UpdateState.Ready -> "Actualización lista"
                is UpdateState.Failed -> "No se ha podido actualizar"
                else -> "Actualización disponible"
            },
            style = Fluent.style(14, FontWeight.SemiBold),
            modifier = Modifier.clickable(onClickLabel = "Abrir Actualizaciones") { app.go(com.rubengb.kalena.desktop.Route.Updates) }.pointerHoverIcon(PointerIcon.Hand),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).clickable(onClickLabel = "Abrir Actualizaciones") { app.go(com.rubengb.kalena.desktop.Route.Updates) }) {
            Text(
                when (u) {
                    is UpdateState.Downloading -> "Kalena ${info.version}: ${(u.fraction * 100).toInt()} %"
                    is UpdateState.Ready -> "Reinicia Kalena para terminar de instalar la versión ${info.version}."
                    is UpdateState.Failed -> u.message
                    else -> "Kalena ${info.version} está lista para descargarse e instalarse."
                },
                style = Fluent.style(14, color = Fluent.textSecondary), maxLines = 1,
            )
            if (u is UpdateState.Downloading) FluentProgress(u.fraction, Modifier.padding(top = 4.dp).widthIn(max = 320.dp))
        }
        Spacer(Modifier.width(12.dp))
        when (u) {
            is UpdateState.Available -> FluentButton("Actualizar", app::downloadUpdate, accent = true)
            is UpdateState.Downloading -> FluentButton("Cancelar", app::cancelUpdate)
            is UpdateState.Ready -> FluentButton("Reiniciar ahora", app::installUpdate, accent = true)
            is UpdateState.Failed -> FluentButton("Reintentar", app::downloadUpdate)
            else -> {}
        }
        Spacer(Modifier.width(4.dp))
        CloseGlyph { app.updateBarHidden = true }
    }
}

@Composable
private fun CloseGlyph(onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Box(
        Modifier.size(38.dp, 32.dp).clip(RoundedCornerShape(4.dp)).background(if (hovered) Fluent.control else Color.Transparent)
            .hoverable(source).clickable(source, null, onClickLabel = "Más tarde", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { FluentIcon(Fluent.CLOSE, Icons.Rounded.Close, Fluent.text, 12.dp) }
}

/**
 * Ajustes → «Actualizaciones de Kalena», as Windows Update's page: the state in big with its
 * icon, when it last looked, the button, and the version on offer with its progress below.
 */
@Composable
fun UpdatePanel(app: AppState, modifier: Modifier = Modifier) {
    val u = app.update
    Column(modifier.widthIn(max = 1000.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Actualizaciones de Kalena", style = Fluent.style(28, FontWeight.SemiBold), modifier = Modifier.padding(bottom = 16.dp))
        FluentCard {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                StateIcon(u)
                Spacer(Modifier.width(20.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        when (u) {
                            UpdateState.Checking -> "Buscando actualizaciones…"
                            UpdateState.UpToDate -> "Estás al día"
                            is UpdateState.Available, is UpdateState.Downloading -> "Hay actualizaciones disponibles"
                            is UpdateState.Ready -> "Reinicio necesario"
                            is UpdateState.Failed -> "Hubo problemas al actualizar"
                            UpdateState.Idle -> "Kalena para Windows ${BuildInfo.VERSION}"
                        },
                        style = Fluent.style(20, FontWeight.SemiBold),
                    )
                    Text(
                        when (u) {
                            is UpdateState.Ready -> "Kalena se cerrará un momento y volverá a abrirse con la versión ${u.info.version}."
                            is UpdateState.Failed -> u.message
                            else -> lastCheckText(app.prefs.lastUpdateCheck)
                        },
                        style = Fluent.style(14, color = Fluent.textSecondary),
                    )
                }
                Spacer(Modifier.width(16.dp))
                when (u) {
                    UpdateState.Checking -> FluentButton("Buscar actualizaciones", {}, enabled = false)
                    is UpdateState.Available -> FluentButton("Descargar e instalar", app::downloadUpdate, accent = true)
                    is UpdateState.Downloading -> FluentButton("Cancelar", app::cancelUpdate)
                    is UpdateState.Ready -> FluentButton("Reiniciar ahora", app::installUpdate, accent = true)
                    is UpdateState.Failed -> if (u.info != null) FluentButton("Reintentar", app::downloadUpdate, accent = true)
                        else FluentButton("Reintentar", { app.checkForUpdate() }, accent = true)
                    else -> FluentButton("Buscar actualizaciones", { app.checkForUpdate() }, accent = true)
                }
            }
        }
        val info = when (u) {
            is UpdateState.Available -> u.info
            is UpdateState.Downloading -> u.info
            is UpdateState.Ready -> u.info
            is UpdateState.Failed -> u.info
            else -> null
        }
        if (info != null) {
            FluentCard {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Kalena para Windows ${info.version}", style = Fluent.style(14))
                            Text(
                                when (u) {
                                    is UpdateState.Downloading -> "Descargando: ${(u.fraction * 100).toInt()} %"
                                    is UpdateState.Ready -> "Pendiente de reinicio"
                                    is UpdateState.Failed -> "Error de descarga"
                                    else -> "Descarga pendiente" + (if (info.size > 0) " · ${sizeText(info.size)}" else "")
                                },
                                style = Fluent.style(12, color = Fluent.textSecondary),
                            )
                        }
                    }
                    if (u is UpdateState.Downloading) FluentProgress(u.fraction, Modifier.padding(top = 10.dp))
                }
            }
        }
        FluentCard {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                FluentIcon(Fluent.INFO, Icons.Rounded.Info, Fluent.text, 18.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Versión instalada", style = Fluent.style(14))
                    Text("Kalena para Windows ${BuildInfo.VERSION} · la música suena con mpv, dentro de Kalena", style = Fluent.style(12, color = Fluent.textSecondary))
                }
            }
        }
    }
}

@Composable
private fun StateIcon(u: UpdateState) {
    Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
        when (u) {
            UpdateState.UpToDate -> {
                FluentIcon(Fluent.SYNC, Icons.Rounded.Sync, Fluent.accent, 44.dp)
                Box(Modifier.align(Alignment.BottomEnd).size(22.dp).clip(CircleShape).background(Fluent.success), contentAlignment = Alignment.Center) {
                    FluentIcon(Fluent.CHECK, Icons.Rounded.Check, Color.Black, 12.dp)
                }
            }
            is UpdateState.Failed -> {
                FluentIcon(Fluent.SYNC, Icons.Rounded.Sync, Fluent.accent, 44.dp)
                Box(Modifier.align(Alignment.BottomEnd).size(22.dp).clip(CircleShape).background(Fluent.critical), contentAlignment = Alignment.Center) {
                    FluentIcon(Fluent.ERROR, Icons.Rounded.ErrorOutline, Color.Black, 12.dp)
                }
            }
            is UpdateState.Available, is UpdateState.Downloading, is UpdateState.Ready ->
                FluentIcon(Fluent.DOWNLOAD, Icons.Rounded.Download, Fluent.accent, 44.dp)
            else -> FluentIcon(Fluent.SYNC, Icons.Rounded.Sync, Fluent.accent, 44.dp)
        }
    }
}

private fun lastCheckText(ms: Long): String {
    if (ms <= 0) return "Todavía no se ha buscado ninguna actualización"
    val at = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    val today = LocalDate.now()
    val day = when (at.toLocalDate()) {
        today -> "hoy"
        today.minusDays(1) -> "ayer"
        else -> at.format(DateTimeFormatter.ofPattern("d 'de' MMMM", Locale.forLanguageTag("es-ES")))
    }
    return "Última comprobación: $day, ${at.format(DateTimeFormatter.ofPattern("H:mm"))}"
}

private fun sizeText(bytes: Long) = String.format(Locale.forLanguageTag("es-ES"), "%.1f MB", bytes / 1_048_576f)
