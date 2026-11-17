package com.rubengb.kalena.ui.material

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.circle
import androidx.graphics.shapes.rectangle
import androidx.graphics.shapes.star
import androidx.graphics.shapes.toPath

/**
 * Material 3 Expressive's shapes (Rubén, 15-nov, 13:04: «que respete el diseño Material de Google
 * pero sin copiar estilos de otros»), drawn with Google's own shape library (androidx.graphics
 * shapes, stable). Material 3's `MaterialShapes` with them is still in its alpha; these follow its
 * definitions (a star of so many points, so deep, so rounded), normalised to the box they clip.
 */
object ExpressiveShapes {
    val cookie9: RoundedPolygon = RoundedPolygon.star(9, innerRadius = 0.8f, rounding = CornerRounding(0.5f)).normalized()
    val cookie12: RoundedPolygon = RoundedPolygon.star(12, innerRadius = 0.8f, rounding = CornerRounding(0.5f)).normalized()
    val clover4: RoundedPolygon = RoundedPolygon.star(4, innerRadius = 0.2f, rounding = CornerRounding(0.4f), innerRounding = CornerRounding(0f)).normalized()
    val sunny: RoundedPolygon = RoundedPolygon.star(8, innerRadius = 0.8f, rounding = CornerRounding(0.15f)).normalized()
    val softBurst: RoundedPolygon = RoundedPolygon.star(10, innerRadius = 0.7f, rounding = CornerRounding(0.25f)).normalized()
    val circle: RoundedPolygon = RoundedPolygon.circle(numVertices = 9).normalized()

    val Cookie9: Shape = PolygonShape(cookie9)
    val Cookie12: Shape = PolygonShape(cookie12)
    val Clover4: Shape = PolygonShape(clover4)
    val Sunny: Shape = PolygonShape(sunny)
    val SoftBurst: Shape = PolygonShape(softBurst)

    /** Material's arch: a square whose top is a half circle. */
    val Arch: Shape = androidx.compose.foundation.shape.RoundedCornerShape(topStartPercent = 50, topEndPercent = 50, bottomStartPercent = 14, bottomEndPercent = 14)

    /** The shapes a row of pictures goes through, one after another. */
    val cycle: List<Shape> = listOf(Cookie9, Arch, Clover4, Sunny, androidx.compose.foundation.shape.CircleShape, SoftBurst)
}

/** The new Material's shapes (Rubén's brief of 15-nov, «Cider»). */
object CiderShapes {
    /** The mini's cover: a square with 12 corners at 44 (12 / 44 of its side), to morph into [ExpressiveShapes.cookie12]. */
    val miniCover: RoundedPolygon = RoundedPolygon.rectangle(width = 2f, height = 2f, rounding = CornerRounding(2f * 12f / 44f)).normalized()
}

/** A [RoundedPolygon] (normalised to 0…1) as a Compose [Shape], stretched to the box. */
class PolygonShape(private val polygon: RoundedPolygon) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = polygon.toPath(android.graphics.Path())
        val m = android.graphics.Matrix()
        m.setScale(size.width, size.height)
        path.transform(m)
        return Outline.Generic(path.asComposePath())
    }
}

/** One shape becoming another ([progress] 0 → [from], 1 → [to]), as Material's morphing buttons. */
class MorphShape(private val morph: Morph, private val progress: () -> Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = morph.toPath(progress().coerceIn(0f, 1f), android.graphics.Path())
        val m = android.graphics.Matrix()
        m.setScale(size.width, size.height)
        path.transform(m)
        return Outline.Generic(path.asComposePath())
    }
}
