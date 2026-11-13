package com.rubengb.kalena.artwork

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.rubengb.kalena.data.artwork.AppleLooks
import com.rubengb.kalena.data.artwork.CoverMatch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Rubén, 13-nov, 10:41: «en la portada de Short 'n Sweet (Deluxe) me pone la portada animada de
 * Short 'n Sweet la normal animada, tienes que poner algún filtro para no tener 2 portadas en 1
 * misma canción». Apple's moving cover only over the same picture ([CoverMatch]), and the same
 * edition looked for first ([AppleLooks.pickAlbum]).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34])
class CoverMatchTest {

    /** A made-up cover: rings of [hue] on a dark ground, [size] pixels, [shift] moves the rings. */
    private fun cover(hue: Float, size: Int, shift: Float = 0f): Bitmap {
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(Color.HSVToColor(floatArrayOf(hue, 0.6f, 0.25f)))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = size / 18f }
        for (k in 1..5) {
            p.color = Color.HSVToColor(floatArrayOf((hue + k * 9f) % 360f, 0.7f, 0.5f + k * 0.08f))
            c.drawCircle(size * (0.5f + shift), size * 0.5f, size * k / 11f, p)
        }
        return b
    }

    /** The same picture as another source gives it: another size and a little noise (JPEG). */
    private fun asElsewhere(b: Bitmap, size: Int): Bitmap {
        val s = Bitmap.createScaledBitmap(b, size, size, true).copy(Bitmap.Config.ARGB_8888, true)
        val r = java.util.Random(7)
        for (y in 0 until size) for (x in 0 until size) {
            val c = s.getPixel(x, y)
            fun n(v: Int) = (v + r.nextInt(7) - 3).coerceIn(0, 255)
            s.setPixel(x, y, Color.rgb(n(Color.red(c)), n(Color.green(c)), n(Color.blue(c))))
        }
        return s
    }

    @Test fun theSameCoverFromTwoPlacesIsTheSame() {
        val mine = cover(330f, 160)            // Jellyfin's, at the size asked
        val theirs = asElsewhere(cover(330f, 600), 128)  // Apple's preview, another size, recompressed
        val d = CoverMatch.difference(mine, theirs)
        assertTrue("the same cover: $d", d < 4f)   // measured on real covers: 0.2 … 2.7
        assertTrue(CoverMatch.same(mine, theirs))
    }

    @Test fun anotherEditionsCoverIsNot() {
        // Another picture: another colour, or the same colours laid out otherwise.
        val normal = cover(200f, 160)
        assertFalse("another colour: ${CoverMatch.difference(normal, cover(30f, 128))}", CoverMatch.same(normal, cover(30f, 128)))
        val moved = cover(200f, 128, shift = 0.3f)
        val d = CoverMatch.difference(normal, moved)
        assertTrue("the rings elsewhere: $d", d > CoverMatch.SAME_AT_MOST)
    }

    private fun album(id: String, name: String, artist: String) = JsonObject(
        mapOf("collectionId" to JsonPrimitive(id), "collectionName" to JsonPrimitive(name), "artistName" to JsonPrimitive(artist)),
    )

    @Test fun theSameEditionFirst() {
        val found = listOf(
            album("1", "Short n' Sweet", "Sabrina Carpenter"),
            album("2", "Short n' Sweet (Deluxe)", "Sabrina Carpenter"),
        )
        assertEquals("2", AppleLooks.pickAlbum(found, "Short n' Sweet (Deluxe)", "Sabrina Carpenter")!!["collectionId"].toString().trim('"'))
        assertEquals("1", AppleLooks.pickAlbum(found, "Short n' Sweet", "Sabrina Carpenter")!!["collectionId"].toString().trim('"'))
        // Apple without the deluxe one (as in its search, 13-nov): the normal one, and its picture
        // is then looked at (CoverMatch) before moving.
        assertEquals("1", AppleLooks.pickAlbum(found.take(1), "Short n' Sweet (Deluxe)", "Sabrina Carpenter")!!["collectionId"].toString().trim('"'))
        // Another artist's album with the title: no.
        assertNull(AppleLooks.pickAlbum(listOf(album("3", "Short n' Sweet", "Piano Covers")), "Short n' Sweet", "Sabrina Carpenter"))
    }
}
