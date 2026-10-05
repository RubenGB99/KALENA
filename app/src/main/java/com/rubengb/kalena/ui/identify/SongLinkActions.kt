package com.rubengb.kalena.ui.identify

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * What the user can do with an identified song's link: copy it to Android's clipboard, or open
 * it with Android's standard mechanism (whatever app handles it). Nothing is played,
 * downloaded or automated by Kalena.
 */
object SongLinkActions {
    fun copy(context: Context, url: String) {
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("Spotify", url))
    }

    fun open(context: Context, url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            // Nothing can open it: the user can still copy the link.
        }
    }
}
