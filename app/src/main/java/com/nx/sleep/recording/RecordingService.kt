package com.nx.sleep.recording

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.nx.sleep.MainActivity
import com.nx.sleep.NxSleepApp
import com.nx.sleep.R
import com.nx.sleep.alarm.SmartAlarm
import com.nx.sleep.audio.EngineListener
import com.nx.sleep.audio.EpochData
import com.nx.sleep.audio.EventClassifier
import com.nx.sleep.audio.IrregularSilence
import com.nx.sleep.audio.LabeledFingerprint
import com.nx.sleep.audio.RawEvent
import com.nx.sleep.audio.RecordingEngine
import com.nx.sleep.audio.SoundClass
import com.nx.sleep.audio.Wav
import com.nx.sleep.audio.YamnetModel
import com.nx.sleep.data.EpochEntity
import com.nx.sleep.data.EventEntity
import com.nx.sleep.data.NightEntity
import com.nx.sleep.data.NightStatus
import com.nx.sleep.health.HealthConnect
import com.nx.sleep.settings.AppSettings
import com.nx.sleep.settings.RecordMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Service de premier plan « microphone » : fonctionne écran verrouillé toute la nuit, sans Internet.
 * L'analyse se fait trame par trame ; seuls les événements utiles sont conservés.
 */
class RecordingService : Service() {
    private val app get() = application as NxSleepApp
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val classifyExecutor = Executors.newSingleThreadExecutor { Thread(it, "nx-classify").apply { priority = Thread.NORM_PRIORITY - 1 } }
    @Volatile private var running = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var worker: Thread? = null
    private var lastNotifUpdate = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> { if (running) running = false else stopSelf(); return START_NOT_STICKY }
        }
        if (running) return START_NOT_STICKY
        val startedAt = System.currentTimeMillis()
        try {
            ServiceCompat.startForeground(this, NOTIF_ID, notification(startedAt, "Préparation du microphone…"),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } catch (e: Exception) {
            // Android refuse un service micro démarré depuis l'arrière-plan : on l'indique clairement.
            RecordingState.update { it.copy(running = false, starting = false, error = "Démarrage refusé par Android : ouvrez l'application puis réessayez.") }
            stopSelf(); return START_NOT_STICKY
        }
        running = true
        RecordingState.update { LiveState(starting = true, startedAt = startedAt) }
        wakeLock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "nxsleep:night").apply {
            setReferenceCounted(false); acquire(14 * 60 * 60 * 1000L)
        }
        worker = thread(name = "nx-audio", priority = Thread.MAX_PRIORITY) { runNight(startedAt) }
        return START_NOT_STICKY
    }

    private fun runNight(startedAt: Long) {
        val settings = runBlocking { app.settings.current() }
        val model = YamnetModel.load(this)
        val classifier = EventClassifier(model)
        classifier.personal = runBlocking { app.db.events().corrections() }.mapNotNull { e ->
            EventClassifier.decode(e.fingerprint)?.let { LabeledFingerprint(it, SoundClass.of(e.userLabel)) }
        }
        val initialFloor = settings.calibratedFloorDb ?: -60.0
        val nightId = runBlocking {
            app.db.nights().insert(NightEntity(startedAt = startedAt, recordMode = settings.recordMode.name, initialFloorDb = initialFloor,
                sensitivity = settings.sensitivity, modelUsed = model != null))
        }
        val audioFile = if (settings.recordMode == RecordMode.FULL) File(app.repository.nightsDir, "$nightId.aac") else null
        if (audioFile != null) runBlocking { app.db.nights().get(nightId)?.let { app.db.nights().update(it.copy(audioPath = audioFile.absolutePath)) } }

        val alarm = if (settings.smartAlarmEnabled) SmartAlarm.window(startedAt, settings) else null
        alarm?.let { SmartAlarm.scheduleBackstop(this, it.second) }
        RecordingState.update {
            it.copy(running = true, starting = false, nightId = nightId, startedAt = startedAt, modelLoaded = model != null,
                alarmTarget = alarm?.second, alarmWindowStart = alarm?.first, recordMode = settings.recordMode.name)
        }

        val processor = EventProcessor(nightId, settings, classifier)
        var alarmFired = false
        val engine = RecordingEngine(startedAt, settings.sensitivity, initialFloor, object : EngineListener {
            override fun onEpoch(epoch: EpochData) {
                runBlocking {
                    app.db.epochs().insert(EpochEntity(nightId = nightId, startMs = epoch.startMs, meanDb = epoch.meanDb, peakDb = epoch.peakDb,
                        floorDb = epoch.floorDb, activity = epoch.activity, events = epoch.events, bpm = epoch.bpm, bpmConfidence = epoch.bpmConfidence))
                    app.db.nights().heartbeat(nightId, System.currentTimeMillis())
                }
                RecordingState.update { it.copy(bpm = epoch.bpm, bpmConfidence = epoch.bpmConfidence) }
                if (alarm != null && !alarmFired && System.currentTimeMillis() >= alarm.first && epoch.activity > 0.2) {
                    alarmFired = true; SmartAlarm.ring(this@RecordingService, "Mouvements détectés dans votre fenêtre de réveil")
                }
            }
            override fun onEvent(event: RawEvent) {
                classifyExecutor.execute {
                    val saved = processor.process(event)
                    if (alarm != null && !alarmFired && event.startMs >= alarm.first &&
                        saved.type in setOf(SoundClass.MOVEMENT.name, SoundClass.SPEECH.name, SoundClass.COUGH.name)) {
                        alarmFired = true; SmartAlarm.ring(this@RecordingService, "Vous bougez : c'est le bon moment pour se réveiller")
                    }
                }
            }
            override fun onIrregular(silence: IrregularSilence) {
                classifyExecutor.execute { processor.irregular(silence) }
            }
        })

        var record: AudioRecord? = null
        var aac: AacWriter? = null
        var failures = 0
        try {
            aac = audioFile?.let { runCatching { AacWriter(it, 16000, settings.quality.aacBitrate) }.getOrNull() }
            val buf = ShortArray(engine.frameSize)
            val levels = ArrayDeque<Float>()
            while (running) {
                if (record == null) {
                    record = openMic()
                    if (record == null) {
                        failures++
                        RecordingState.update { it.copy(micOk = false, error = "Microphone indisponible (appel en cours ?) — nouvelle tentative…") }
                        if (failures > 120) break
                        SystemClock.sleep(5000); continue
                    }
                    RecordingState.update { it.copy(micOk = true, error = null) }
                }
                var got = 0
                while (got < buf.size && running) {
                    val n = record.read(buf, got, buf.size - got)
                    if (n < 0) { got = -1; break }
                    got += n
                }
                if (got < 0) { runCatching { record.stop(); record.release() }; record = null; continue }
                if (got < buf.size) break
                engine.feedFrame(buf, buf.size)
                aac?.write(buf, buf.size)
                val norm = ((engine.levelDb - engine.floorDb) / 40.0).coerceIn(0.0, 1.0).toFloat()
                levels.addLast(norm); if (levels.size > 160) levels.removeFirst()
                RecordingState.update {
                    it.copy(levelDb = engine.levelDb, floorDb = engine.floorDb, active = engine.active, levels = levels.toList(),
                        counts = processor.counts.toMap(), lastDetection = processor.last)
                }
                val now = System.currentTimeMillis()
                if (alarm != null && !alarmFired && now >= alarm.second) { alarmFired = true; SmartAlarm.ring(this, "Heure de réveil") }
                if (now - lastNotifUpdate > 60_000) { lastNotifUpdate = now; updateNotification(startedAt, processor); aac?.flush() }
            }
        } catch (t: Throwable) {
            RecordingState.update { it.copy(error = "Erreur d'enregistrement : ${t.message}") }
        } finally {
            runCatching { record?.stop() }; runCatching { record?.release() }
            engine.finish()
            aac?.close()
            classifyExecutor.shutdown()
            classifyExecutor.awaitTermination(60, TimeUnit.SECONDS)
            model?.close()
            val endedAt = System.currentTimeMillis()
            runBlocking {
                app.db.nights().get(nightId)?.let { n ->
                    app.db.nights().update(n.copy(status = NightStatus.COMPLETE, endedAt = endedAt, lastHeartbeat = endedAt))
                }
                if (settings.healthConnect) {
                    val ok = HealthConnect.writeSleepSession(this@RecordingService, startedAt, endedAt)
                    if (ok) app.db.nights().get(nightId)?.let { app.db.nights().update(it.copy(healthConnectSynced = true)) }
                }
                app.repository.applyRetention(settings.retentionDays, settings.keepFavorites)
            }
            if (alarm != null) SmartAlarm.cancelBackstop(this)
            RecordingState.update { LiveState(nightId = nightId) }
            wakeLock?.let { if (it.isHeld) it.release() }
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun openMic(): AudioRecord? {
        val rate = 16000
        val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val size = maxOf(min, rate * 2 * 2)
        for (source in listOf(MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.MIC)) {
            try {
                @Suppress("MissingPermission")
                val r = AudioRecord(source, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size)
                if (r.state == AudioRecord.STATE_INITIALIZED) {
                    r.startRecording()
                    if (r.recordingState == AudioRecord.RECORDSTATE_RECORDING) return r
                }
                r.release()
            } catch (_: Exception) {
            }
        }
        return null
    }

    /** Classification, contexte (épisodes de ronflement) et persistance des événements. */
    inner class EventProcessor(private val nightId: Long, private val settings: AppSettings, private val classifier: EventClassifier) {
        val counts = HashMap<SoundClass, Int>()
        @Volatile var last: LiveDetection? = null
        private var lastSnoreEnd = 0L
        private var clips = 0
        private val perClassClips = HashMap<SoundClass, Int>()

        fun process(e: RawEvent): EventEntity {
            val c = classifier.classify(e.pcm, e.lowRatio, e.flatness, e.durationSec, e.fingerprint)
            var type = c.type; var conf = c.confidence
            val gap = e.startMs - lastSnoreEnd
            val snoreGroup = c.groups["snore"] ?: 0.0
            // Continuité d'épisode : un ronflement revient toutes les 2 à 12 s environ.
            if (type == SoundClass.SNORE && gap in 2000..12000) conf = minOf(0.99, conf + 0.15)
            else if (type in setOf(SoundClass.BREATHING, SoundClass.UNKNOWN) && snoreGroup >= 0.06 && gap in 1500..12000) { type = SoundClass.SNORE; conf = 0.45 }
            if (type == SoundClass.SNORE) lastSnoreEnd = e.endMs
            counts[type] = (counts[type] ?: 0) + 1

            val cap = when (type) { SoundClass.SNORE -> 450; SoundClass.AMBIENT -> if (settings.saveAmbientClips) 80 else 0; SoundClass.BREATHING -> 120; else -> 120 }
            var clipPath: String? = null
            if (clips < 900 && (perClassClips[type] ?: 0) < cap) {
                val f = File(app.repository.clipsDir, "${nightId}_${e.startMs}.wav")
                runCatching { Wav.write(f, e.clip) }.onSuccess { clipPath = f.absolutePath; clips++; perClassClips[type] = (perClassClips[type] ?: 0) + 1 }
            }
            val entity = EventEntity(nightId = nightId, startMs = e.startMs, endMs = e.endMs, type = type.name, confidence = conf, detail = c.detail,
                peakDb = e.peakDb, meanDb = e.meanDb, floorDb = e.floorDb, clipPath = clipPath, clipStartMs = e.clipStartMs,
                fingerprint = EventClassifier.encode(e.fingerprint), modelUsed = c.usedModel)
            runBlocking { app.db.events().insert(entity) }
            last = LiveDetection(type, e.startMs, conf, c.detail)
            return entity
        }

        fun irregular(s: IrregularSilence) {
            counts[SoundClass.IRREGULAR] = (counts[SoundClass.IRREGULAR] ?: 0) + 1
            val detail = if (s.endedWithLoudSound) "Silence suivi d'un son fort (expérimental)" else "Silence inhabituel (expérimental)"
            runBlocking {
                app.db.events().insert(EventEntity(nightId = nightId, startMs = s.startMs, endMs = s.endMs, type = SoundClass.IRREGULAR.name,
                    confidence = s.confidence, detail = detail, peakDb = 0.0, meanDb = 0.0, floorDb = 0.0))
            }
        }
    }

    private fun notification(startedAt: Long, text: String): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_RECORDING, true)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, NxSleepApp.CH_NIGHT)
            .setSmallIcon(R.drawable.ic_stat_moon)
            .setContentTitle("NX Sleep veille sur votre nuit")
            .setContentText(text)
            .setWhen(startedAt).setUsesChronometer(true).setShowWhen(true)
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(open)
            .setColor(0xFF8B5CF6.toInt())
            .build()
    }

    private fun updateNotification(startedAt: Long, p: EventProcessor) {
        val snores = p.counts[SoundClass.SNORE] ?: 0
        val total = p.counts.values.sum()
        val text = "Micro actif · $snores ronflement${if (snores > 1) "s" else ""} · $total sons analysés"
        getSystemService(android.app.NotificationManager::class.java).notify(NOTIF_ID, notification(startedAt, text))
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Balayer l'application des récents n'interrompt pas la nuit : le service continue.
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        running = false
        worker?.join(5000)
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.nx.sleep.STOP"
        const val NOTIF_ID = 42

        fun start(context: Context) {
            RecordingState.update { it.copy(starting = true, error = null) }
            context.startForegroundService(Intent(context, RecordingService::class.java))
        }

        fun stop(context: Context) {
            context.startService(Intent(context, RecordingService::class.java).setAction(ACTION_STOP))
        }
    }
}
