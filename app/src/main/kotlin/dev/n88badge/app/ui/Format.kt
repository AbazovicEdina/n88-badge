package dev.n88badge.app.ui

import java.util.Locale
import kotlin.math.roundToLong

/** Sizes as the badge counts them (1 KB = 1024 bytes), in German notation. */
fun formatSize(bytes: Long): String = when {
    bytes < 1024 * 1024 -> "${maxOf(1, (bytes / 1024.0).roundToLong())}\u00A0KB"
    // from 10 MB on the decimal no longer says anything
    bytes < 10 * 1024 * 1024 -> String.format(Locale.GERMANY, "%.1f\u00A0MB", bytes / (1024.0 * 1024.0))
    else -> "${(bytes / (1024.0 * 1024.0)).roundToLong()}\u00A0MB"
}

/** "32 Sek.", from one minute on "1:12 Min.": how long something plays. */
fun formatLength(ms: Long): String = if (ms < 59_500) "${(ms + 500) / 1000}\u00A0Sek." else formatDuration(ms) + "\u00A0Min."

/** "0:05": a point in a video. */
fun formatDuration(ms: Long): String {
    val s = (ms + 500) / 1000
    return "%d:%02d".format(s / 60, s % 60)
}
