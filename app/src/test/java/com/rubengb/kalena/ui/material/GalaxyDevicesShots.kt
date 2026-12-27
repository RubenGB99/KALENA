package com.rubengb.kalena.ui.material

import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import com.rubengb.kalena.connect.ConnectDevice
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Galaxy keeps its sheet (3.16.15). */
@org.robolectric.annotation.Config(qualifiers = "w412dp-h915dp-xhdpi")
class GalaxyDevicesShots : MaterialShots() {
    @Test fun sheet() {
        assumeTrue(System.getProperty("shots") != null)
        playing(song("The Fate of Ophelia", "Taylor Swift"))
        @Suppress("UNCHECKED_CAST") val devices = container.connect.javaClass.getDeclaredField("_devices").apply { isAccessible = true }.get(container.connect) as MutableStateFlow<List<ConnectDevice>>
        devices.value = listOf(ConnectDevice("st", "dt", "Tablet de Rubén", "Kalena", null, null, null, 0, 0, true, emptyList(), null, 0))
        compose.mainClock.autoAdvance = false
        setGalaxy { com.rubengb.kalena.ui.player.DevicePickerSheet {} }
        repeat(40) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(50) }
        val b = compose.onNode(isDialog()).captureToImage().asAndroidBitmap()
        java.io.File(out, "esc_galaxy.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
}
