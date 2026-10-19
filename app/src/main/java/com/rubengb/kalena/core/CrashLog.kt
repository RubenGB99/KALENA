package com.rubengb.kalena.core

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File

/**
 * When Kalena closes by an error (2.33.1: it closed right after its logo on Rubén's phone, and the
 * error could not be seen from here), what went wrong is kept on this phone only, and the next
 * time it opens it is shown on a plain screen before anything else runs, to copy it and send it.
 * Only the error and where it happened: never addresses, names, tokens or anything of the library.
 */
object CrashLog {
    private const val FILE = "last-crash.txt"
    /** Shown only for a crash this recent (a later normal start forgets it). */
    private const val RECENT_MS = 30 * 60_000L

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { File(app.filesDir, FILE).writeText(describe(app, thread, error)) }
            previous?.uncaughtException(thread, error)
        }
    }

    /** The last error, if Kalena closed by one a moment ago and it has not been seen yet. */
    fun recent(context: Context): String? = runCatching {
        val f = File(context.filesDir, FILE)
        if (!f.exists()) return null
        val text = f.readText()
        // Old, or from another version (one already fixed by an update): forgotten.
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        if (System.currentTimeMillis() - f.lastModified() > RECENT_MS || !text.startsWith("Kalena $version ")) {
            f.delete()
            null
        } else text
    }.getOrNull()

    fun forget(context: Context) {
        runCatching { File(context.filesDir, FILE).delete() }
    }

    private fun describe(context: Context, thread: Thread, error: Throwable): String = buildString {
        val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
        append("Kalena ").append(version).append(" · Android ").append(android.os.Build.VERSION.RELEASE)
            .append(" · ").append(android.os.Build.MODEL).append('\n')
        append("Hilo: ").append(thread.name).append("\n\n")
        var e: Throwable? = error
        var depth = 0
        while (e != null && depth < 4) {
            if (depth > 0) append("\nCausa: ")
            // The type only, not the message (a message can carry an address or a name).
            append(e.javaClass.name).append('\n')
            e.stackTrace.take(25).forEach { append("  at ").append(it.toString()).append('\n') }
            e = e.cause
            depth++
        }
    }

    /** A plain screen (no Compose, nothing of Kalena's) with the error, to copy it and go on. */
    fun show(activity: Activity, text: String, onContinue: () -> Unit) {
        val pad = (16 * activity.resources.displayMetrics.density).toInt()
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(18, 18, 22))
            setPadding(pad, pad * 3, pad, pad)
        }
        root.addView(TextView(activity).apply {
            this.text = "Kalena se cerró por un error. Copia este texto y mándaselo a quien te ayuda con Kalena."
            setTextColor(Color.WHITE)
            textSize = 17f
        })
        val scroll = ScrollView(activity)
        scroll.addView(TextView(activity).apply {
            this.text = text
            setTextColor(Color.rgb(210, 210, 215))
            textSize = 11f
            setTextIsSelectable(true)
            setPadding(0, pad, 0, pad)
        })
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        val buttons = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END }
        buttons.addView(Button(activity).apply {
            this.text = "Copiar"
            setOnClickListener {
                val clipboard = activity.getSystemService(ClipboardManager::class.java)
                clipboard.setPrimaryClip(ClipData.newPlainText("Error de Kalena", text))
            }
        })
        buttons.addView(Button(activity).apply {
            this.text = "Abrir Kalena"
            setOnClickListener {
                forget(activity)
                onContinue()
            }
        })
        root.addView(buttons)
        activity.setContentView(root)
    }
}
