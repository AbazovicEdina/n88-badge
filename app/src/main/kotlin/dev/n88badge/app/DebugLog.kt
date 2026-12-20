package dev.n88badge.app

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Protocol log for development builds only, kept in the app's private files (never sent anywhere).
 * Release builds log nothing.
 */
class DebugLog(context: Context) {
    private val file = File(context.filesDir, "badge-log.txt")
    private val time = SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT)

    fun log(message: String) {
        if (!BuildConfig.DEBUG) return
        synchronized(this) {
            if (file.length() > MAX_BYTES) file.writeText("")
            file.appendText("${time.format(Date())}  $message\n")
        }
    }

    private companion object {
        const val MAX_BYTES = 2_000_000L
    }
}
