package com.rubengb.kalena.data.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A published release of Kalena (GitHub Releases API, only the fields Kalena uses). */
@Serializable
data class GithubRelease(
    @SerialName("tag_name") val tag: String,
    val name: String? = null,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GithubAsset> = emptyList(),
)

@Serializable
data class GithubAsset(
    val name: String,
    @SerialName("browser_download_url") val url: String,
    val size: Long = 0,
)

/** A newer Kalena that can be installed. */
data class AppUpdate(
    val version: String,
    val notes: List<String>,
    val apkUrl: String,
    val sizeBytes: Long,
    /** History of every version (published next to the APK), if the release has it. */
    val changelogUrl: String? = null,
)

/** Kind of change in the history. */
enum class ChangeKind(val single: String, val plural: String) {
    NEW("novedad", "Novedades"),
    IMPROVEMENT("mejora", "Mejoras"),
    FIX("corrección", "Correcciones"),
}

/** History of versions (`kalena-changelog.json`, written from docs/changelog.json). */
@Serializable
data class Changelog(val versions: List<ChangelogVersion> = emptyList())

@Serializable
data class ChangelogVersion(
    val version: String,
    /** ISO date, e.g. "2026-10-05". */
    val date: String = "",
    val changes: List<ChangelogItem> = emptyList(),
) {
    fun count(kind: ChangeKind) = changes.count { it.kind == kind }
}

@Serializable
data class ChangelogItem(
    /** "novedad", "mejora" or "correccion". */
    val type: String,
    val text: String,
) {
    val kind: ChangeKind
        get() = when (type.lowercase()) {
            "mejora" -> ChangeKind.IMPROVEMENT
            "correccion", "corrección" -> ChangeKind.FIX
            else -> ChangeKind.NEW
        }
}

object UpdateRules {
    private val apkName = Regex("""^Kalena-(\d+(?:\.\d+)*)\.apk$""")
    const val CHANGELOG_ASSET = "kalena-changelog.json"
    private const val NOTES_START = "<!-- kalena-notes -->"
    private const val NOTES_END = "<!-- /kalena-notes -->"
    private val buildMark = Regex("""<!--\s*kalena-build:\s*(\d+)\s*-->""")

    /** Compares dotted version numbers ("2.1.10" > "2.1.9"); missing parts count as 0. */
    fun compare(a: String, b: String): Int {
        val x = a.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val y = b.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = (x.getOrElse(i) { 0 }).compareTo(y.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        return 0
    }

    /** Build number the release declares (the internal number Android compares), if any. */
    fun build(body: String?): Long? = body?.let { buildMark.find(it)?.groupValues?.get(1)?.toLongOrNull() }

    /**
     * The update offered by [release] for an app at [currentVersion] / [currentBuild], or null
     * when there is none: drafts and pre-releases are ignored, and only the normal APK
     * ("Kalena-X.Y.Z.apk", not the test build) counts. Newer means a higher build number, so the
     * visible version can restart (2.2.3 → 1.0.0); releases without one compare the version.
     */
    fun updateFrom(release: GithubRelease, currentVersion: String, currentBuild: Long = 0): AppUpdate? {
        if (release.draft || release.prerelease) return null
        val asset = release.assets.firstOrNull { apkName.matches(it.name) } ?: return null
        val version = apkName.find(asset.name)!!.groupValues[1]
        val build = build(release.body)
        val newer = if (build != null && currentBuild > 0) build > currentBuild
        else compare(version, currentVersion.substringBefore('-')) > 0
        if (!newer) return null
        if (!asset.url.startsWith("https://")) return null
        val changelog = release.assets.firstOrNull { it.name == CHANGELOG_ASSET }?.url?.takeIf { it.startsWith("https://") }
        return AppUpdate(version, notes(release.body), asset.url, asset.size, changelog)
    }

    /** "Novedades": the notes block written by the build, one point per item. */
    fun notes(body: String?): List<String> {
        if (body.isNullOrBlank()) return emptyList()
        val start = body.indexOf(NOTES_START)
        val end = body.indexOf(NOTES_END)
        if (start < 0 || end <= start) return emptyList()
        return body.substring(start + NOTES_START.length, end)
            .split(';', '\n')
            .map { it.trim().trimStart('-', '•', '*').trim() }
            .filter { it.isNotEmpty() }
            .map { it.replaceFirstChar(Char::uppercase) }
    }
}
