package dev.n88badge.app.badge

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dev.n88badge.app.MainActivity
import dev.n88badge.app.R
import dev.n88badge.app.container
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Keeps the app running while a clip is made and sent, also when the user leaves the app: Android
 * may stop a background app at any time, but not one with a visible foreground service. Shows the
 * progress as a notification and, at the end, one that says it is done (or what went wrong).
 */
class UploadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watching = false
    private var reminder: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = container
        if (intent?.action == ACTION_CANCEL) {
            app.uploads.cancel()
            stop()
            return START_NOT_STICKY
        }
        createChannels(this)
        try {
            startForeground(ID_PROGRESS, progress(app.uploads.state.value, app.badge.step.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } catch (e: Exception) {
            // without the Bluetooth permission there is nothing to keep running
            app.debugLog.log("upload service not started: ${e.javaClass.simpleName}")
            stopSelf()
            return START_NOT_STICKY
        }
        if (!watching) {
            watching = true
            scope.launch {
                app.uploads.state.combine(app.badge.step) { s, step -> s to step }.collect { (s, step) ->
                    when (s) {
                        null -> stop()
                        is UploadState.Done, is UploadState.Failed -> { finished(s); stop() }
                        else -> notify(ID_PROGRESS, progress(s, step))
                    }
                    askForButton(s is UploadState.Transferring && step == BadgeStep.Searching)
                }
            }
        }
        return START_NOT_STICKY
    }

    /**
     * While the badge is searched for: asks for its Bluetooth button with sound and vibration, and again
     * if nothing happens. Making the clips takes a while, so nobody may be looking any more. With the
     * upload screen in front a vibration is enough, because the screen says the rest.
     */
    private fun askForButton(on: Boolean) {
        if (on == (reminder != null)) return
        reminder?.cancel()
        reminder = null
        getSystemService(NotificationManager::class.java).cancel(ID_BUTTON)
        if (!on) return
        reminder = scope.launch {
            for (pause in REMIND_AFTER_MS) {
                delay(pause)  // the first one is short: a badge that shows its QR code is found at once
                if (container.uploads.watched) {
                    getSystemService(VibratorManager::class.java).defaultVibrator.vibrate(VibrationEffect.createWaveform(BUZZ_MS, -1))
                } else {
                    getSystemService(NotificationManager::class.java).cancel(ID_BUTTON)  // so it makes itself heard again
                    notify(ID_BUTTON, button())
                }
            }
        }
    }

    private fun button(): Notification = NotificationCompat.Builder(this, CHANNEL_BUTTON)
        .setSmallIcon(R.drawable.ic_stat_badge)
        .setContentTitle(getString(R.string.press_button))
        .setContentText(getString(R.string.press_button_hint))
        .setCategory(NotificationCompat.CATEGORY_REMINDER)
        .setContentIntent(openApp(this))
        .build()

    private fun progress(s: UploadState?, step: BadgeStep): Notification {
        val (title, percent) = when {
            s is UploadState.Rendering -> getString(R.string.notify_rendering) to s.progress
            s is UploadState.Choosing -> getString(R.string.notify_choose) to null
            step is BadgeStep.Searching -> getString(R.string.notify_searching) to null
            step is BadgeStep.Working && step.progress != null -> getString(R.string.notify_transfer) to step.progress
            else -> getString(R.string.notify_transfer) to null
        }
        val cancel = PendingIntent.getService(
            this, 1, Intent(this, UploadService::class.java).setAction(ACTION_CANCEL), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_stat_badge)
            .setContentTitle(title)
            .setContentText(if (s is UploadState.Choosing) getString(R.string.notify_choose_text) else getString(R.string.notify_leave_ok))
            .setProgress(100, percent ?: 0, percent == null)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openApp(this))
            .addAction(0, getString(R.string.cancel), cancel)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun finished(s: UploadState) {
        val done = s is UploadState.Done
        val n = NotificationCompat.Builder(this, CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_stat_badge)
            .setContentTitle(getString(if (done) R.string.notify_done else R.string.notify_failed))
            .setContentText(getString(if (done) R.string.upload_done_note else R.string.notify_failed_text))
            .setAutoCancel(true)
            .setContentIntent(openApp(this))
            .build()
        notify(ID_DONE, n)
    }

    private fun notify(id: Int, n: Notification) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            getSystemService(NotificationManager::class.java).notify(id, n)
        }
    }

    private fun stop() {
        askForButton(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        askForButton(false)
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_PROGRESS = "upload"
        private const val CHANNEL_DONE = "upload_done"
        private const val CHANNEL_BUTTON = "upload_button"
        private const val ID_PROGRESS = 1
        private const val ID_DONE = 2
        private const val ID_BUTTON = 3
        private val REMIND_AFTER_MS = longArrayOf(1_500, 30_000, 45_000)
        private val BUZZ_MS = longArrayOf(0, 120, 100, 120)
        private const val ACTION_CANCEL = "dev.n88badge.app.CANCEL_UPLOAD"

        fun start(context: Context) {
            context.getSystemService(NotificationManager::class.java).cancel(ID_DONE)
            runCatching { ContextCompat.startForegroundService(context, Intent(context, UploadService::class.java)) }
        }

        private fun createChannels(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_PROGRESS, context.getString(R.string.notify_channel_progress), NotificationManager.IMPORTANCE_LOW),
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_BUTTON, context.getString(R.string.notify_channel_button), NotificationManager.IMPORTANCE_HIGH)
                    .apply { enableVibration(true) },
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_DONE, context.getString(R.string.notify_channel_done), NotificationManager.IMPORTANCE_DEFAULT),
            )
        }

        /** Brings the app back as it was, like tapping its icon. */
        private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
            PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
