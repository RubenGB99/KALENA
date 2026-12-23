package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.LocalLayoutClass

/** PROPUESTA (23-dic, solo para capturas; no se fusiona): tres Bibliotecas distintas para que Rubén elija. */
object LibraryTrial {
    class Item(val kind: String, val title: String, val by: String, val art: ArtworkRef?, val pinned: Boolean = false, val down: Boolean = false)
    class Track(val n: Int, val title: String, val time: String)
    /** 0: la de ahora; 1 índice; 2 lista; 3 muro. [page]: la segunda imagen de cada una. */
    var variant = 0
    var page = 0
    var items: List<Item> = emptyList()
    var tracks: List<Track> = emptyList()
}

private val SECTIONS = listOf(
    Triple("queue_music", "Playlists", "24"), Triple("person", "Artistas", "186"), Triple("album", "Álbumes", "412"),
    Triple("music_note", "Canciones", "5.230"), Triple("download", "Descargadas", "38"),
)

@Composable
fun LibraryProposal(padding: PaddingValues) {
    val tablet = LocalLayoutClass.current != LayoutClass.COMPACT
    Box(Modifier.fillMaxSize().statusBarsPadding()) {
        when (LibraryTrial.variant) {
            1 -> if (tablet) IndexTablet(padding) else IndexPhone(padding)
            2 -> if (tablet) ListTablet(padding) else MixedList(padding, Modifier.fillMaxSize(), LibraryTrial.page)
            else -> Wall(padding, tablet)
        }
    }
}

@Composable private fun T(s: String, style: androidx.compose.ui.text.TextStyle, color: Color = MaterialTheme.colorScheme.onSurface, m: Modifier = Modifier) =
    Text(s, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = m)

@Composable private fun Pic(i: LibraryTrial.Item, m: Modifier, corner: Dp, size: ArtSize = ArtSize.MEDIUM) =
    Artwork(i.art, contentDescription = null, modifier = m, size = size, shape = if (i.kind == "Artista") CircleShape else RoundedCornerShape(corner), monogram = i.title.takeIf { i.kind == "Artista" })

@Composable private fun Head(title: String, back: Boolean = false, vararg icons: String) {
    val tablet = LocalLayoutClass.current != LayoutClass.COMPACT
    Row(Modifier.fillMaxWidth().padding(start = if (back) 4.dp else 16.dp, end = 4.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (back) IconButton48("arrow_back", "Atrás", tint = MaterialTheme.colorScheme.onSurface) {}
        T(title, MaterialTitles.screen(tablet), m = Modifier.weight(1f))
        icons.forEach { IconButton48(it, it) {} }
    }
}

@Composable private fun Cell(i: LibraryTrial.Item, m: Modifier = Modifier, corner: Dp = 10.dp) = Column(m, horizontalAlignment = if (i.kind == "Artista") Alignment.CenterHorizontally else Alignment.Start) {
    Pic(i, Modifier.fillMaxWidth().aspectRatio(1f), corner)
    T(i.title, MaterialTheme.typography.titleSmall, m = Modifier.padding(top = 8.dp))
    if (i.kind != "Artista") T(i.by, MaterialTheme.typography.bodySmall, MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun LazyListScope.grid(items: List<LibraryTrial.Item>, cols: Int, side: Dp, gap: Dp) = items.chunked(cols).forEachIndexed { r, row ->
    item(key = "g$r") {
        Row(Modifier.fillMaxWidth().padding(horizontal = side).padding(bottom = gap + 4.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
            row.forEach { Cell(it, Modifier.weight(1f)) }
            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable private fun Tools(sort: String, count: String, side: Dp) = Row(Modifier.fillMaxWidth().padding(start = side, end = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    MSym("swap_vert", size = 20.dp, tint = MaterialTheme.colorScheme.primary)
    T(sort, MaterialTheme.typography.labelLarge)
    T(count, MaterialTheme.typography.labelLarge, MaterialTheme.colorScheme.onSurfaceVariant, Modifier.weight(1f).padding(start = 6.dp))
    IconButton48("grid_view", "Visualización") {}
}

// ------------------------------------------------------------------ 1. Índice

@Composable private fun IndexPhone(padding: PaddingValues) {
    val s = MaterialTheme.colorScheme
    val all = LibraryTrial.items
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        if (LibraryTrial.page == 1) {
            item { Head("Álbumes", true, "search") }
            item { Tools("Añadidos", "412 álbumes", 16.dp) }
            grid(all.filter { it.kind == "Álbum" }, 2, 16.dp, 14.dp)
            return@LazyColumn
        }
        item { Head("Biblioteca", false, "add") }
        SECTIONS.forEachIndexed { n, (icon, name, count) ->
            item(key = name) {
                Column(Modifier.clickable {}.padding(start = 16.dp)) {
                    Row(Modifier.fillMaxWidth().height(56.dp).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        MSym(icon, size = 26.dp, tint = s.primary)
                        T(name, MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight(550), fontSize = 20.sp), m = Modifier.weight(1f).padding(start = 18.dp))
                        T(count, MaterialTheme.typography.bodyLarge, s.onSurfaceVariant)
                        MSym("chevron_right", size = 22.dp, tint = s.onSurfaceVariant)
                    }
                    if (n < SECTIONS.lastIndex) Box(Modifier.padding(start = 44.dp).fillMaxWidth().height(1.dp).background(s.outlineVariant.copy(alpha = 0.45f)))
                }
            }
        }
        item { ForYouHead("Fijados") }
        item {
            FadingRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val pins = all.filter { it.pinned }
                items(pins.size) { Column(Modifier.width(92.dp), horizontalAlignment = Alignment.CenterHorizontally) { Pic(pins[it], Modifier.size(92.dp), 10.dp); T(pins[it].title, MaterialTheme.typography.labelMedium, m = Modifier.padding(top = 6.dp)) } }
            }
        }
        item { ForYouHead("Recién añadido", action = "Ver todo") }
        grid(all.filter { it.kind == "Álbum" }, 2, 16.dp, 14.dp)
    }
}

@Composable private fun IndexTablet(padding: PaddingValues) {
    val s = MaterialTheme.colorScheme
    val all = LibraryTrial.items
    val cols = if (LocalPlayerBeside.current() > 0.5f) 3 else 5
    Row(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.width(300.dp).fillMaxHeight(), contentPadding = PaddingValues(start = 12.dp, bottom = padding.calculateBottomPadding())) {
            item { Head("Biblioteca") }
            SECTIONS.forEach { (icon, name, count) ->
                item(key = name) {
                    val on = name == if (LibraryTrial.page == 1) "Artistas" else "Álbumes"
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp).height(52.dp).clip(RoundedCornerShape(14.dp)).background(if (on) s.surfaceContainerHighest else Color.Transparent).clickable {}.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        MSym(icon, size = 24.dp, fill = on, tint = if (on) s.primary else s.onSurfaceVariant)
                        T(name, MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(if (on) 700 else 500)), m = Modifier.weight(1f).padding(start = 14.dp))
                        T(count, MaterialTheme.typography.bodyMedium, s.onSurfaceVariant)
                    }
                }
            }
            item { T("Fijados", MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(700)), m = Modifier.padding(start = 14.dp, top = 24.dp, bottom = 6.dp)) }
            all.filter { it.pinned }.forEach { p ->
                item(key = "p" + p.title) {
                    Row(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(14.dp)).clickable {}.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Pic(p, Modifier.size(42.dp), 8.dp, ArtSize.SMALL)
                        Column(Modifier.padding(start = 12.dp)) { T(p.title, MaterialTheme.typography.titleSmall); T(p.kind, MaterialTheme.typography.bodySmall, s.onSurfaceVariant) }
                    }
                }
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxHeight(), contentPadding = PaddingValues(start = 12.dp, bottom = padding.calculateBottomPadding())) {
            val kind = if (LibraryTrial.page == 1) "Artista" else "Álbum"
            item { Head(if (kind == "Artista") "Artistas" else "Álbumes", false, "search", "add") }
            item { Tools(if (kind == "Artista") "Nombre" else "Añadidos", if (kind == "Artista") "186 artistas" else "412 álbumes", 16.dp) }
            grid(all.filter { it.kind == kind }, cols, 16.dp, 18.dp)
        }
    }
}

// ------------------------------------------------------------------ 2. Lista única

@Composable private fun Pill(label: String, on: Boolean) {
    val s = MaterialTheme.colorScheme
    Box(Modifier.height(38.dp).clip(CircleShape).background(if (on) s.onSurface else s.surfaceContainerHigh).clickable {}.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
        T(label, MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight(650)), if (on) s.surface else s.onSurface)
    }
}

@Composable private fun MixedList(padding: PaddingValues, m: Modifier, page: Int, chosen: String? = null) {
    val s = MaterialTheme.colorScheme
    val names = listOf("Todo", "Playlists", "Artistas", "Álbumes", "Canciones", "Descargadas")
    val shown = if (page == 1) LibraryTrial.items.filter { it.kind == "Artista" }.sortedBy { it.title } else LibraryTrial.items.sortedByDescending { it.pinned }
    LazyColumn(m, contentPadding = padding) {
        item { Head("Biblioteca", false, "search", "add") }
        item {
            FadingRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(names.size) { Pill(names[it], it == if (page == 1) 2 else 0) } }
        }
        item { Box(Modifier.padding(top = 8.dp)) { Tools(if (page == 1) "Nombre" else "Recientes", if (page == 1) "186 artistas" else "", 16.dp) } }
        items(shown.size, key = { shown[it].kind + shown[it].title }) { n ->
            val i = shown[n]
            if (page == 1 && (n == 0 || shown[n - 1].title.first() != i.title.first()))
                T(i.title.take(1), MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(750)), s.primary, Modifier.padding(start = 16.dp, top = 10.dp, bottom = 2.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp).clip(RoundedCornerShape(14.dp)).background(if (i.title == chosen) s.surfaceContainerHighest else Color.Transparent).clickable {}.padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Pic(i, Modifier.size(64.dp), 8.dp, ArtSize.SMALL)
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    T(i.title, MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(600), fontSize = 17.sp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(top = 2.dp)) {
                        if (i.pinned && page == 0) MSym("push_pin", size = 15.dp, fill = true, tint = s.primary)
                        if (i.down) MSym("check_circle", size = 15.dp, fill = true, tint = s.onSurfaceVariant)
                        T(if (i.kind == "Artista") (if (page == 1) i.by else "Artista") else "${i.kind} · ${i.by}", MaterialTheme.typography.bodyMedium, s.onSurfaceVariant)
                    }
                }
                IconButton48(if (i.kind == "Artista") "chevron_right" else "more_vert", "Más") {}
            }
        }
    }
}

@Composable private fun ListTablet(padding: PaddingValues) {
    val s = MaterialTheme.colorScheme
    val album = LibraryTrial.items.first { it.kind == "Álbum" }
    // Con el reproductor abierto al lado no cabe el álbum: la lista sola.
    if (LocalPlayerBeside.current() > 0.5f) { MixedList(padding, Modifier.fillMaxSize(), LibraryTrial.page); return }
    Row(Modifier.fillMaxSize()) {
        MixedList(padding, Modifier.width(420.dp).fillMaxHeight(), LibraryTrial.page, album.title)
        LazyColumn(Modifier.weight(1f).fillMaxHeight().padding(top = 12.dp, end = 16.dp, start = 8.dp).clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(s.surfaceContainerLow), contentPadding = PaddingValues(24.dp, 24.dp, 24.dp, padding.calculateBottomPadding())) {
            item {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(24.dp), modifier = Modifier.padding(bottom = 20.dp)) {
                    Pic(album, Modifier.size(232.dp), 14.dp, ArtSize.LARGE)
                    Column(Modifier.weight(1f)) {
                        T("ÁLBUM", MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp, fontWeight = FontWeight(700)), s.onSurfaceVariant)
                        Text(album.title, style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight(800)), color = s.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        T(album.by, MaterialTheme.typography.titleMedium, s.primary, Modifier.padding(top = 4.dp))
                        T("2025 · ${LibraryTrial.tracks.size} canciones · 35 min", MaterialTheme.typography.bodyMedium, s.onSurfaceVariant)
                        Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MaterialButton("Reproducir", "play_arrow", filled = true, iconFill = true, height = 48.dp, onClick = {})
                            MaterialButton("Aleatorio", "shuffle", filled = false, height = 48.dp, onClick = {})
                        }
                    }
                }
            }
            LibraryTrial.tracks.forEach { t ->
                item(key = t.n) {
                    Row(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(12.dp)).clickable {}.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        T("${t.n}", MaterialTheme.typography.bodyLarge, s.onSurfaceVariant, Modifier.width(36.dp))
                        T(t.title, MaterialTheme.typography.bodyLarge, m = Modifier.weight(1f))
                        T(t.time, MaterialTheme.typography.bodyMedium, s.onSurfaceVariant)
                        IconButton48("more_vert", "Más") {}
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ 3. Muro

@Composable private fun WallTile(i: LibraryTrial.Item, m: Modifier, big: Boolean) = Box(m.clickable {}) {
    Artwork(i.art, contentDescription = null, modifier = Modifier.fillMaxSize(), size = if (big) ArtSize.LARGE else ArtSize.MEDIUM, shape = RoundedCornerShape(0.dp))
    Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.82f))))
    Column(Modifier.align(Alignment.BottomStart).padding(if (big) 16.dp else 8.dp)) {
        Text(i.title, style = if (big) MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight(800), lineHeight = 25.sp) else MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight(700)), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (big && i.kind != "Artista") T(i.by, MaterialTheme.typography.bodyMedium, Color.White.copy(alpha = 0.8f))
    }
}

@Composable private fun Wall(padding: PaddingValues, tablet: Boolean) {
    val s = MaterialTheme.colorScheme
    val artists = LibraryTrial.page == 1
    val list = LibraryTrial.items.filter { it.kind == if (artists) "Artista" else "Álbum" }
    Column(Modifier.fillMaxSize()) {
        // Las secciones son el propio título, en grande; se deslizan.
        FadingRow(Modifier.padding(top = 12.dp, bottom = 12.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            val names = if (artists) listOf("Artistas", "Canciones", "Playlists", "Álbumes") else listOf("Álbumes", "Artistas", "Canciones", "Playlists")
            items(names.size) { T(names[it], MaterialTitles.screen(tablet), if (it == 0) s.onSurface else s.onSurface.copy(alpha = 0.3f)) }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val gap = 3.dp
            val cols = if (!tablet) (if (artists) 2 else 3) else if (LocalPlayerBeside.current() > 0.5f) 5 else 7
            val u = (maxWidth - gap * (cols - 1)) / cols
            LazyColumn(contentPadding = PaddingValues(bottom = padding.calculateBottomPadding())) {
                if (!tablet && artists) { // Las fotos, de dos en dos.
                    list.chunked(2).forEachIndexed { r, row -> item(key = r) { Row(Modifier.padding(bottom = gap), horizontalArrangement = Arrangement.spacedBy(gap)) { row.forEach { WallTile(it, Modifier.width(u).height(u * 1.15f), true) } } } }
                    return@LazyColumn
                }
                // Bloques de dos filas: una grande y el resto pequeñas; la grande cambia de lado.
                val small = (cols - 2) * 2
                list.chunked(small + 1).forEachIndexed { b, block ->
                    item(key = b) {
                        Row(Modifier.padding(bottom = gap), horizontalArrangement = Arrangement.spacedBy(gap)) {
                            val big = @Composable { WallTile(block[0], Modifier.size(u * 2 + gap), true) }
                            val rest = @Composable {
                                Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                                    block.drop(1).chunked(cols - 2).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(gap)) { r.forEach { WallTile(it, Modifier.size(u), false) } } }
                                }
                            }
                            if (b % 2 == 0) { big(); rest() } else { rest(); big() }
                        }
                    }
                }
            }
        }
    }
}
