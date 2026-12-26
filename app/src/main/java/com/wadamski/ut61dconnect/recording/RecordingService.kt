package com.wadamski.ut61dconnect.recording

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.wadamski.ut61dconnect.MainActivity
import com.wadamski.ut61dconnect.Ut61dApplication
import com.wadamski.ut61dconnect.model.RecorderConfig
import com.wadamski.ut61dconnect.model.RecorderPhase
import com.wadamski.ut61dconnect.model.RecorderStatus
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** User-initiated USB connected-device foreground service. It holds the same
 * measurement engine as the screen, never opens a second connection. */
class RecordingService : Service() {
    companion object {
        private const val CHANNEL_ID = "usb_recording"
        private const val NOTIFICATION_ID = 6102
        private const val ACTION_START = "com.wadamski.ut61dconnect.START_RECORDING"
        private const val ACTION_STOP = "com.wadamski.ut61dconnect.STOP_RECORDING"
        private const val DURATION = "duration"
        private const val INTERVAL = "interval"

        private fun createChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(NotificationManager::class.java)
                manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Rejestracja USB",NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Stan rejestracji pomiarów i przycisk zakończenia"
                    setSound(null,null)
                })
            }
        }

        fun requestStart(context: Context, config: RecorderConfig) {
            val app = context.applicationContext as Ut61dApplication
            createChannel(context)
            val manager = context.getSystemService(NotificationManager::class.java)
            val channelEnabled = Build.VERSION.SDK_INT < 26 ||
                manager.getNotificationChannel(CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled() || !channelEnabled) {
                app.session.backgroundStartFailed("Włącz powiadomienia rejestratora w ustawieniach Androida lub odznacz tryb pracy w tle.")
                return
            }
            if (!app.reserveRecordingService()) return
            try {
                ContextCompat.startForegroundService(context, Intent(context,RecordingService::class.java).apply {
                    action = ACTION_START
                    putExtra(DURATION,config.durationSeconds)
                    putExtra(INTERVAL,config.intervalSeconds)
                })
            } catch (e: Exception) {
                app.session.backgroundStartFailed("Nie można uruchomić rejestracji w tle: ${e.message}")
                app.releaseRecordingService()
            }
        }
    }

    private val app get() = application as Ut61dApplication
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var running = false
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            if (running) app.session.stopRecording() else stopSelf()
            return START_NOT_STICKY
        }
        if (running) return START_NOT_STICKY
        if (intent?.action != ACTION_START || !app.hasRecordingReservation()) {
            stopSelf()
            return START_NOT_STICKY
        }
        val config = runCatching { RecorderConfig(intent.getIntExtra(DURATION,0),intent.getIntExtra(INTERVAL,-1)) }.getOrNull()
        if (config == null) {
            app.session.backgroundStartFailed("Nieprawidłowa konfiguracja rejestratora.")
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            createChannel(this)
            ServiceCompat.startForeground(this,NOTIFICATION_ID,notification("Uruchamianie rejestracji USB…",true),
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0)
            val power = getSystemService(PowerManager::class.java)
            wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"UT61D:Recording").apply {
                setReferenceCounted(false)
                acquire((config.durationSeconds + 60L)*1000L)
            }
            if (!app.session.startBackgroundRecording(config)) {
                app.session.backgroundStartFailed("Nie rozpoczęto rejestracji. Sprawdź połączenie USB.")
                stopSelf()
                return START_NOT_STICKY
            }
            running = true
            scope.launch {
                app.session.uiState.map { it.recorder }.distinctUntilChanged().collect { status ->
                    if (status.active || status.phase == RecorderPhase.WAITING_SAVE || status.phase == RecorderPhase.SAVING) {
                        runCatching { getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(statusText(status), status.active)) }
                    } else {
                        running = false
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        runCatching { getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(statusText(status),false,terminal=true)) }
                        stopSelf()
                        cancel()
                    }
                }
            }
        } catch (e: Exception) {
            app.session.backgroundStartFailed("Nie można uruchomić usługi USB: ${e.message}")
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun statusText(status: RecorderStatus): String = when (status.phase) {
        RecorderPhase.ACTIVE -> "${status.count} próbek • pozostało ${status.remainingSeconds} s" +
            if (status.checkpointError) " • błąd dziennika" else " • utrwalono ${status.checkpointed}"
        RecorderPhase.WAITING_SAVE, RecorderPhase.SAVING -> "Zapisywanie ${status.count} próbek…"
        RecorderPhase.SAVED -> "Zapisano ${status.count} próbek w archiwum"
        RecorderPhase.ERROR -> "Błąd zapisu – otwórz aplikację i ponów"
        RecorderPhase.EMPTY -> "Zakończono – brak próbek"
        RecorderPhase.IDLE -> "Rejestracja zakończona"
    }

    private fun notification(message: String, canStop: Boolean, terminal: Boolean = false): Notification {
        val open = PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        },PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getService(this,1,Intent(this,RecordingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("UT61D+ • rejestracja USB")
            .setContentText(message)
            .setContentIntent(open)
            .setOngoing(!terminal)
            .setOnlyAlertOnce(true)
            .setAutoCancel(terminal)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .apply { if (canStop) addAction(android.R.drawable.ic_media_pause,"Zakończ i zapisz",stop) }
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        if (running) app.session.stopRecording()
        running = false
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        app.releaseRecordingService()
        super.onDestroy()
    }
}
