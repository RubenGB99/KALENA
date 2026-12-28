package com.rubengb.kalena.update

import com.rubengb.kalena.data.update.ChangeBlock
import com.rubengb.kalena.data.update.ChangelogItem
import com.rubengb.kalena.data.update.ChangelogVersion
import com.rubengb.kalena.data.update.GithubAsset
import com.rubengb.kalena.data.update.GithubRelease
import com.rubengb.kalena.data.update.UpdateRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateRulesTest {

    private fun release(vararg assets: String, body: String? = null, prerelease: Boolean = false) = GithubRelease(
        tag = "build-60",
        body = body,
        prerelease = prerelease,
        assets = assets.map { GithubAsset(it, "https://github.com/x/y/releases/download/build-60/$it", 4_700_000) },
    )

    @Test
    fun versionsCompareNumerically() {
        assertTrue(UpdateRules.compare("2.1.10", "2.1.9") > 0)
        assertTrue(UpdateRules.compare("2.2.0", "2.1.12") > 0)
        assertEquals(0, UpdateRules.compare("2.2", "2.2.0"))
        assertTrue(UpdateRules.compare("1.9.9", "2.0.0") < 0)
    }

    @Test
    fun theProfileOfThatVersionComesWithIt() {
        assertTrue(UpdateRules.updateFrom(release("Kalena-2.2.0.apk", "Kalena-2.2.0.dm"), "2.1.2")!!.profileUrl!!.endsWith("Kalena-2.2.0.dm"))
        assertNull(UpdateRules.updateFrom(release("Kalena-2.2.0.apk", "Kalena-2.1.9.dm", "Kalena-Reloj-1.18.0.dm"), "2.1.2")!!.profileUrl)
    }

    @Test
    fun onlyTheNormalApkOfANewerVersionIsOffered() {
        val r = release("Kalena-2.2.0-pruebas.apk", "Kalena-2.2.0.aab", "Kalena-2.2.0.apk")
        val update = UpdateRules.updateFrom(r, "2.1.2")!!
        assertEquals("2.2.0", update.version)
        assertTrue(update.apkUrl.endsWith("/Kalena-2.2.0.apk"))
        assertNull(UpdateRules.updateFrom(r, "2.2.0"))
        assertNull(UpdateRules.updateFrom(r, "2.2.0-debug"))
        assertNull(UpdateRules.updateFrom(release("Kalena-2.2.0-pruebas.apk"), "2.1.2"))
        assertNull(UpdateRules.updateFrom(release("Kalena-2.2.0.apk", prerelease = true), "2.1.2"))
    }

    @Test
    fun theBuildNumberDecidesSoTheVersionCanRestart() {
        val r = release("Kalena-1.0.0.apk", body = "<!-- kalena-build: 56 -->\n<!-- kalena-notes -->\nx\n<!-- /kalena-notes -->")
        assertEquals(56L, UpdateRules.build(r.body))
        // 1.0.0 (build 56) replaces 2.2.3 (build 55)…
        assertEquals("1.0.0", UpdateRules.updateFrom(r, "2.2.3", 55)!!.version)
        // …but is not offered again once installed, nor to a newer build.
        assertNull(UpdateRules.updateFrom(r, "1.0.0", 56))
        assertNull(UpdateRules.updateFrom(r, "1.0.0", 60))
    }

    @Test
    fun notesAreReadFromTheirBlock() {
        val body = "<!-- kalena-notes -->\nmodos de pantalla renovados; actualizaciones desde la app\n<!-- /kalena-notes -->\n\nCompilación automática."
        assertEquals(listOf("Modos de pantalla renovados", "Actualizaciones desde la app"), UpdateRules.notes(body))
        assertEquals(emptyList<String>(), UpdateRules.notes("Compilación automática."))
    }

    @Test
    fun versionsFromTwoZeroShowNovedadesAndArreglos() {
        val changes = listOf(ChangelogItem("novedad", "a"), ChangelogItem("mejora", "b"), ChangelogItem("corrección", "c"), ChangelogItem("arreglo", "d"))
        val old = ChangelogVersion("1.9.5", changes = changes).blocks()
        assertEquals(listOf(ChangeBlock.Kind.ALL), old.map { it.kind })
        assertEquals(changes, old.single().items)
        val new = ChangelogVersion("2.0.0", changes = changes).blocks()
        assertEquals(listOf(ChangeBlock.Kind.NEW, ChangeBlock.Kind.FIXES), new.map { it.kind })
        assertEquals(listOf("2 novedades", "2 arreglos"), new.map { it.label })
        assertEquals(listOf(ChangeBlock.Kind.NEW), ChangelogVersion("2.1.0", changes = changes.take(1)).blocks().map { it.kind })
    }
}
