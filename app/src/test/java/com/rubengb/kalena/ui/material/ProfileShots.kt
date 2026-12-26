package com.rubengb.kalena.ui.material

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.data.recap.ListeningLog
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.time.YearMonth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction

/** Perfil and «Tu mes en Kalena» in style Material. */
open class ProfileShots : MaterialShots() {
    private fun seed() = runBlocking {
        val now = YearMonth.now()
        val base = now.atDay(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        listOf("Shameless" to "Camila Cabello", "Believer" to "Imagine Dragons", "SUPERESTRELLA" to "Aitana", "Shameless" to "Camila Cabello", "Night Changes" to "One Direction").forEachIndexed { i, (t, a) ->
            repeat(6 - i) { k -> container.listeningLog.record(ListeningLog.Play(base + (i * 3 + k) * 86_400_000L / 2, "id-$t", t, listOf(a), album = "A-$a", albumId = "al-$a", ms = 200_000, dur = 200_000)) }
        }
    }

    /** Signed in, as Jellyfin says it (and with a photo, when the machine has the folder of covers). */
    private fun me(name: String = "Rubén", admin: Boolean = true, photo: Boolean = false) {
        val f = com.rubengb.kalena.data.repository.UserRepository::class.java.getDeclaredField("_profile").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        (f.get(container.users) as kotlinx.coroutines.flow.MutableStateFlow<com.rubengb.kalena.domain.model.UserProfile?>).value = com.rubengb.kalena.domain.model.UserProfile("u", name, if (photo) "t" else null, admin, null)
        if (photo) runBlocking { container.settings.update { it.copy(localAvatarPath = java.io.File(System.getenv("KALENA_REAL_COVERS").orEmpty(), "LOOM.png").path) } }
        val e = com.rubengb.kalena.data.network.EndpointManager::class.java.getDeclaredField("_state").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        (e.get(container.endpoints) as kotlinx.coroutines.flow.MutableStateFlow<com.rubengb.kalena.data.network.ConnectionState>).value = com.rubengb.kalena.data.network.ConnectionState.Connected(
            com.rubengb.kalena.data.network.ActiveEndpoint(com.rubengb.kalena.data.network.EndpointKind.LAN, okhttp3.HttpUrl.Builder().scheme("http").host("localhost").build(), 1, "Jellyfin de casa", "10.10"), com.rubengb.kalena.data.network.NetworkType.WIFI, 1)
    }
    private fun page() {
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3D7F7E.toInt()) {
            val nav = rememberNavController(); val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { AsTab { MaterialProfileScreen(androidx.compose.foundation.layout.PaddingValues(bottom = 90.dp), known = com.rubengb.kalena.domain.model.LibraryCounts(12_345, 1_180, 640)) } }
        }
        repeat(15) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
    }
    /** Everything the page did is still there, one touch away. */
    @Test fun everythingIsThere() {
        me(); page()
        for (t in listOf("Rubén", "Ajustes", "Actualizaciones", "Nombre visible", "Acerca de", "Cerrar sesión", "este mes", "canciones", "álbumes", "artistas")) org.junit.Assert.assertTrue(t, compose.onAllNodesWithText(t).fetchSemanticsNodes().isNotEmpty())
        compose.onNodeWithContentDescription("Cambiar foto de perfil").assertHasClickAction(); compose.onNodeWithContentDescription("Administrador").assertExists()
        for (t in listOf("Ajustes", "Actualizaciones", "Acerca de")) compose.onNodeWithText(t).assertHasClickAction()
        compose.onNodeWithText("Cerrar sesión").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); repeat(10) { Thread.sleep(10); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        compose.onNodeWithText("¿Cerrar sesión?").assertExists()
    }
    @Test fun aLongName() { assumeTrue(System.getProperty("shots") != null); me("Rubén García Bermúdez de Castro y Villanueva"); page(); shot("perfil_largo") }
    @Test fun withPhoto() { assumeTrue(System.getProperty("shots") != null && System.getenv("KALENA_REAL_COVERS") != null); me(photo = true); page(); repeat(10) { Thread.sleep(40); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }; shot("perfil_foto") }

    @Test fun profile() {
        assumeTrue(System.getProperty("shots") != null)
        seed(); me()
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3D7F7E.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { AsTab { MaterialProfileScreen(androidx.compose.foundation.layout.PaddingValues(), known = com.rubengb.kalena.domain.model.LibraryCounts(12_345, 1_180, 640)) } }
        }
        repeat(30) { compose.mainClock.advanceTimeBy(100) }
        shot("profile")
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class ProfileShotsTablet : ProfileShots() {
    override val tablet = true
}

/** 22-dic (Rubén): very big numbers shrink and the four boxes keep their size, phone and tablet. */
open class ProfileStatsShots : MaterialShots() {
    @Test fun bigNumbers() {
        setMaterial(0xFF3D7F7E.toInt()) {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(16.dp)) {
                MaterialProfileStats("0,8 h", 178, 69, 36)
                MaterialProfileStats("12,5 h", 12_345, 1_234, 9_876)
                MaterialProfileStats("12,5 h", 1_234_567, 98_765, 12_345)
                MaterialProfileStats("120 h", 987_654_321, 1_234_567, 99_999)
            }
        }
        compose.waitForIdle()
        if (System.getProperty("shots") != null) shot("profile_stats")
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class ProfileStatsShotsTablet : ProfileStatsShots() {
    override val tablet = true
}
@org.robolectric.annotation.Config(qualifiers = "w412dp-h915dp-xhdpi")
class ProfileShotsTall : ProfileShots()
@org.robolectric.annotation.Config(qualifiers = "w412dp-h915dp-xhdpi")
class ProfileShotsLight : ProfileShots() { override val lightTheme = true }
@org.robolectric.annotation.Config(qualifiers = "w800dp-h1280dp-port-xhdpi")
class ProfileShotsPortrait : ProfileShots() { override val tablet = true }
@org.robolectric.annotation.Config(qualifiers = "w360dp-h640dp-xhdpi")
class ProfileShotsSmall : ProfileShots() { @org.junit.Before fun big() { org.robolectric.RuntimeEnvironment.setFontScale(1.5f) } }
