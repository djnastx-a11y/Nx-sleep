package com.nx.sleep.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import com.nx.sleep.MainActivity
import com.nx.sleep.NxSleepApp
import com.nx.sleep.R
import com.nx.sleep.settings.AppSettings
import java.util.Calendar

/**
 * Réveil intelligent : pendant la fenêtre choisie (10–45 min avant l'heure cible), l'alarme sonne dès que
 * le micro détecte des mouvements ou des paroles (signe d'un sommeil léger) ; sinon elle sonne à l'heure cible.
 * Une alarme système (setAlarmClock) sert de filet de sécurité si l'application était arrêtée.
 */
object SmartAlarm {
    private const val REQ_BACKSTOP = 7001
    const val NOTIF_ALARM = 77

    fun window(startedAt: Long, s: AppSettings): Pair<Long, Long> {
        val c = Calendar.getInstance().apply {
            timeInMillis = startedAt
            set(Calendar.HOUR_OF_DAY, s.alarmHour); set(Calendar.MINUTE, s.alarmMinute); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        if (c.timeInMillis <= startedAt + 30 * 60_000) c.add(Calendar.DAY_OF_YEAR, 1)
        val target = c.timeInMillis
        return (target - s.alarmWindowMin * 60_000L) to target
    }

    private fun backstopIntent(context: Context) = PendingIntent.getBroadcast(
        context, REQ_BACKSTOP, Intent(context, AlarmReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun canExact(context: Context): Boolean {
        val am = context.getSystemService(AlarmManager::class.java)
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
    }

    fun scheduleBackstop(context: Context, at: Long) {
        val am = context.getSystemService(AlarmManager::class.java)
        val show = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        if (canExact(context)) am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), backstopIntent(context))
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, backstopIntent(context))
    }

    fun cancelBackstop(context: Context) = context.getSystemService(AlarmManager::class.java).cancel(backstopIntent(context))

    fun ring(context: Context, reason: String) {
        cancelBackstop(context)
        AlarmPlayer.start(context.applicationContext)
        val full = PendingIntent.getActivity(context, 1, Intent(context, AlarmActivity::class.java).putExtra("reason", reason)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getBroadcast(context, 2, Intent(context, AlarmReceiver::class.java).setAction(ACTION_DISMISS), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(context, NxSleepApp.CH_ALARM)
            .setSmallIcon(R.drawable.ic_stat_moon)
            .setContentTitle("Bonjour ☀ Il est temps de se lever")
            .setContentText(reason)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
            .addAction(0, "Arrêter", stop)
            .setOngoing(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(NOTIF_ALARM, n)
        runCatching { context.startActivity(Intent(context, AlarmActivity::class.java).putExtra("reason", reason).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun dismiss(context: Context) {
        AlarmPlayer.stop()
        context.getSystemService(NotificationManager::class.java).cancel(NOTIF_ALARM)
    }

    fun snooze(context: Context, minutes: Int = 9) {
        dismiss(context)
        scheduleBackstop(context, System.currentTimeMillis() + minutes * 60_000L)
    }

    const val ACTION_DISMISS = "com.nx.sleep.ALARM_DISMISS"
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == SmartAlarm.ACTION_DISMISS) SmartAlarm.dismiss(context)
        else SmartAlarm.ring(context, "Heure de réveil")
    }
}

/** Sonnerie à volume progressif (30 s), sur le flux « alarme ». */
object AlarmPlayer {
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())

    @Synchronized fun start(context: Context) {
        if (player != null) return
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(context, uri); isLooping = true; setVolume(0.05f, 0.05f); prepare(); start()
            }
        }.getOrNull()
        var step = 0
        handler.post(object : Runnable {
            override fun run() {
                val p = player ?: return
                step++
                val v = (0.05f + step / 30f).coerceAtMost(1f)
                runCatching { p.setVolume(v, v) }
                if (v < 1f) handler.postDelayed(this, 1000)
            }
        })
        runCatching {
            val vib = context.getSystemService(Vibrator::class.java)
            vib?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 900), 0))
        }
        appContext = context
    }

    private var appContext: Context? = null

    @Synchronized fun stop() {
        handler.removeCallbacksAndMessages(null)
        runCatching { player?.stop() }; runCatching { player?.release() }
        player = null
        runCatching { appContext?.getSystemService(Vibrator::class.java)?.cancel() }
    }
}
