package dev.n88badge.app.ui.badge

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import dev.n88badge.app.R
import dev.n88badge.app.badge.BadgeStep
import dev.n88badge.app.badge.Problem
import dev.n88badge.app.badge.Work
import dev.n88badge.app.container
import dev.n88badge.app.data.PlaylistEntity
import dev.n88badge.app.ui.GhostButton
import dev.n88badge.app.ui.Hint
import dev.n88badge.app.ui.PaperCard
import dev.n88badge.app.ui.theme.N88
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Makes sure the app may use Bluetooth and that it is on, then runs the action. Returns the function
 * to call from a button.
 */
@Composable
fun rememberBadgeAccess(onDenied: () -> Unit, notifications: Boolean = false, action: () -> Unit): () -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val enable = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (context.container.badge.isBluetoothOn) pending?.invoke()
        pending = null
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        // notifications are welcome but not needed
        if (result.filterKeys { it in PERMISSIONS }.values.all { it }) {
            if (context.container.badge.isBluetoothOn) pending?.invoke().also { pending = null }
            else enable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        } else {
            pending = null
            onDenied()
        }
    }
    return {
        pending = action
        val granted = { p: String -> ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED }
        val missing = PERMISSIONS.filterNot(granted)
        val notify = Manifest.permission.POST_NOTIFICATIONS
        val askNotify = notifications && !granted(notify) && context.container.notificationsAsked.compareAndSet(false, true)
        when {
            missing.isNotEmpty() || askNotify -> permissions.launch((missing + listOfNotNull(notify.takeIf { askNotify })).toTypedArray())
            !context.container.badge.isBluetoothOn -> enable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            else -> { pending = null; action() }
        }
    }
}

private val PERMISSIONS = listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)

/**
 * What is happening with the badge right now, as a card above the screen's buttons. While the app
 * waits for the badge it shows a round badge with a pulsing ring and asks for the button press.
 */
@Composable
fun BadgePanel(step: BadgeStep, onCancel: () -> Unit) {
    if (step == BadgeStep.Idle) return
    PaperCard(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (step == BadgeStep.Searching) PulsingBadge()
            else if (step !is BadgeStep.Working || step.progress == null) CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.5.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stepText(step), style = MaterialTheme.typography.titleSmall)
                // leaving the pairing screen ends the connection, which surprises people
                Hint(stringResource(if (step == BadgeStep.Searching) R.string.press_button_hint else R.string.dont_press))
            }
        }
        if (step is BadgeStep.Working && step.progress != null) {
            LinearProgressIndicator(progress = { step.progress / 100f }, modifier = Modifier.fillMaxWidth())
            remainingText(step.progress)?.let { Hint(it) }
        }
        GhostButton(stringResource(R.string.cancel), onClick = onCancel, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun stepText(step: BadgeStep): String = when (step) {
    BadgeStep.Searching -> stringResource(R.string.press_button)
    BadgeStep.Connecting -> stringResource(R.string.connecting)
    is BadgeStep.Working -> stringResource(
        when (step.what) {
            Work.READING -> R.string.reading
            Work.DELETING -> R.string.deleting
            Work.UPLOADING -> R.string.transferring
        },
    ) + (step.progress?.let { " $it %" } ?: "")
    BadgeStep.Idle -> ""
}

/** "about 2 min left", from how fast the progress moved so far. */
@Composable
private fun remainingText(progress: Int): String? {
    var startedAt by remember { mutableLongStateOf(0L) }
    var startedAtProgress by remember { mutableLongStateOf(0L) }
    val now = SystemClock.elapsedRealtime()
    if (startedAt == 0L || progress < startedAtProgress) { startedAt = now; startedAtProgress = progress.toLong() }
    val done = progress - startedAtProgress
    val elapsed = now - startedAt
    if (done < 3 || elapsed < 3_000) return null
    val leftMs = elapsed * (100 - progress) / done
    return remainingLabel(leftMs)
}

@Composable
fun remainingLabel(ms: Long): String =
    if (ms < 60_000) stringResource(R.string.left_seconds, ((ms + 9_999) / 10_000 * 10).coerceAtLeast(10))
    else stringResource(R.string.left_minutes, (ms + 30_000) / 60_000)

/** "≈ 20 s", "≈ 3 Min.": how long something will take, before it started. */
@Composable
fun aboutLabel(ms: Long): String =
    if (ms < 60_000) stringResource(R.string.about_seconds, ((ms + 9_999) / 10_000 * 10).coerceAtLeast(10))
    else stringResource(R.string.about_minutes, (ms + 30_000) / 60_000)

/** A round badge with a white screen and a ring that pulses around it: "press the button now". */
@Composable
private fun PulsingBadge() {
    val pulse = N88.paper.action
    val button = MaterialTheme.colorScheme.primary
    val casing = MaterialTheme.colorScheme.onSurfaceVariant
    val t by rememberInfiniteTransition(label = "pulse").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Restart), label = "pulse",
    )
    Canvas(Modifier.size(72.dp)) {
        val c = Offset(size.width / 2, size.height / 2)
        val r = size.minDimension * 0.32f
        drawCircle(pulse.copy(alpha = (1 - t) * 0.6f), radius = r + (size.minDimension * 0.17f) * t, center = c, style = Stroke(2.dp.toPx()))
        drawCircle(Color.White, radius = r, center = c)
        drawCircle(casing, radius = r, center = c, style = Stroke(1.5.dp.toPx()))
        // the Bluetooth button, at about four o'clock on the side of the badge
        val rim = r + 2.dp.toPx()
        drawArc(
            button, startAngle = 18f, sweepAngle = 24f, useCenter = false,
            topLeft = Offset(c.x - rim, c.y - rim), size = Size(rim * 2, rim * 2), style = Stroke(4.5.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

/** Short text for a problem; use with stringResource or Resources.getString. */
fun problemRes(problem: Problem): Int = when (problem) {
    Problem.BLUETOOTH_OFF -> R.string.problem_bluetooth_off
    Problem.NOT_FOUND -> R.string.problem_not_found
    Problem.NOT_CONNECTED -> R.string.problem_not_connected
    Problem.REFUSED -> R.string.problem_refused
    Problem.NO_SPACE -> R.string.problem_no_space
    Problem.FAILED -> R.string.problem_failed
    Problem.NOT_CONFIGURED -> R.string.problem_not_configured
    Problem.MEDIA_MISSING -> R.string.problem_media_missing
    Problem.LOST -> R.string.problem_lost
    Problem.SPACE_PENDING -> R.string.problem_space_pending
}

/**
 * How a clip on the badge is called: the playlist name for clips from this app, otherwise the upload
 * time that the vendor app and this app put into the file name (v_<milliseconds>.avi), else [unknown].
 */
@Composable
fun clipLabel(fileName: String, appClips: Map<String, PlaylistEntity>, unknown: String = stringResource(R.string.badge_from_before)): String {
    appClips[fileName]?.let { return it.name }
    val ms = Regex("""(?:v|danmaku)_(\d{12,14})\.avi""", RegexOption.IGNORE_CASE).matchEntire(fileName)?.groupValues?.get(1)?.toLongOrNull()
        ?: return unknown
    val format = SimpleDateFormat("d.M., HH:mm", Locale.GERMANY)
    return stringResource(R.string.badge_clip_from, format.format(Date(ms)))
}

/** "heute, 20:00" or "14.12., 20:00". */
@Composable
fun seenLabel(at: Long): String {
    val time = SimpleDateFormat("HH:mm", Locale.GERMANY).format(Date(at))
    val day = SimpleDateFormat("yyyyMMdd", Locale.ROOT)
    return if (day.format(Date(at)) == day.format(Date())) stringResource(R.string.seen_today, time)
    else SimpleDateFormat("d.M., HH:mm", Locale.GERMANY).format(Date(at))
}
