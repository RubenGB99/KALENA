package com.rubengb.kalena.ui.navigation

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * The tab bar's own icons (Inicio, Playlists, Biblioteca): one family of rounded strokes on a
 * 24 × 24 grid, filled on the active screen. Converted from Jorge's drawings without redrawing
 * them. Black like any icon; [androidx.compose.material3.Icon] tints them.
 */
object NavIcons {
    val Home: ImageVector by lazy {
        icon("KalenaHome") {
            stroke("M4 10.5 12 4l8 6.5V19a1.5 1.5 0 0 1-1.5 1.5h-13A1.5 1.5 0 0 1 4 19z", 2f)
            stroke("M10 20.5V15h4v5.5", 2f)
        }
    }

    val HomeFilled: ImageVector by lazy {
        icon("KalenaHomeFilled") {
            stroke("M4 10.5 12 4l8 6.5V19a1.5 1.5 0 0 1-1.5 1.5h-13A1.5 1.5 0 0 1 4 19zM9.5 20.5v-6h5v6z", 2f, filled = true, evenOdd = true)
        }
    }

    val Playlists: ImageVector by lazy { playlists("KalenaPlaylists", 2f, filledHead = false) }
    val PlaylistsFilled: ImageVector by lazy { playlists("KalenaPlaylistsFilled", 2.4f, filledHead = true) }

    val Library: ImageVector by lazy { library("KalenaLibrary", filled = false) }
    val LibraryFilled: ImageVector by lazy { library("KalenaLibraryFilled", filled = true) }

    private fun playlists(name: String, width: Float, filledHead: Boolean) = icon(name) {
        stroke("M4 7h11", width)
        stroke("M4 12h11", width)
        stroke("M4 17h6", width)
        stroke(circle(16.5f, 17.5f, 2.2f), width, filled = filledHead)
        stroke("M18.7 17.5V9.5l2.3.9", width)
    }

    private fun library(name: String, filled: Boolean) = icon(name) {
        stroke(rect(3.5f, 4.5f, 3.6f, 15f, 1.2f), 1.8f, filled = filled)
        stroke(rect(9f, 4.5f, 3.6f, 15f, 1.2f), 1.8f, filled = filled)
        addGroup(rotate = -10f, pivotX = 17.6f, pivotY = 12f)
        stroke(rect(15.8f, 4.5f, 3.6f, 15f, 1.2f), 1.8f, filled = filled)
        clearGroup()
    }

    private fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .apply(block)
            .build()

    internal fun ImageVector.Builder.stroke(path: String, width: Float, filled: Boolean = false, evenOdd: Boolean = false) {
        addPath(
            pathData = addPathNodes(path),
            pathFillType = if (evenOdd) PathFillType.EvenOdd else PathFillType.NonZero,
            fill = if (filled) SolidColor(Color.Black) else null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }

    private fun circle(cx: Float, cy: Float, r: Float) =
        "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"

    private fun rect(x: Float, y: Float, w: Float, h: Float, r: Float) =
        "M${x + r} ${y}h${w - 2 * r}a$r $r 0 0 1 $r ${r}v${h - 2 * r}a$r $r 0 0 1 ${-r} ${r}h${-(w - 2 * r)}" +
            "a$r $r 0 0 1 ${-r} ${-r}v${-(h - 2 * r)}a$r $r 0 0 1 $r ${-r}z"
}
