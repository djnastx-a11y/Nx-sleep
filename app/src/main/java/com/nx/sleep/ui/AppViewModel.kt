package com.nx.sleep.ui

import android.app.Application
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.nx.sleep.NxSleepApp
import com.nx.sleep.analysis.NightReport
import com.nx.sleep.audio.SoundClass
import com.nx.sleep.data.EventEntity
import com.nx.sleep.data.NightEntity
import com.nx.sleep.export.Backup
import com.nx.sleep.export.CsvExporter
import com.nx.sleep.export.PdfExporter
import com.nx.sleep.export.Share
import com.nx.sleep.recording.RecordingService
import com.nx.sleep.recording.RecordingState
import com.nx.sleep.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.log10
import kotlin.math.sqrt

data class PlayerState(val eventId: Long? = null, val playing: Boolean = false, val positionMs: Long = 0, val durationMs: Long = 0, val envelope: FloatArray = FloatArray(0))

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val nx = app as NxSleepApp
    private val repo = nx.repository
    private val refresh = MutableStateFlow(0)

    val settings: StateFlow<AppSettings> = nx.settings.flow.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings(onboardingDone = true))
    val settingsLoaded = MutableStateFlow(false)
    val live = RecordingState.state
    val nights: StateFlow<List<NightEntity>> = repo.observeNights().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Rapports calculés à partir des données réelles de chaque nuit (jamais de valeurs de démonstration). */
    val reports: StateFlow<List<NightReport>?> = combine(nights, refresh) { n, _ -> n }
        .mapLatest { repo.reports(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val clips: StateFlow<List<EventEntity>> = repo.observeClips().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val selectedNight = MutableStateFlow<Long?>(null)
    val message = MutableStateFlow<String?>(null)
    val recovered = MutableStateFlow(0)

    init {
        viewModelScope.launch {
            nx.settings.current(); settingsLoaded.value = true
            val running = RecordingState.state.value.running || RecordingState.state.value.starting
            recovered.value = repo.recoverInterrupted(running)
        }
        // Rafraîchit les rapports quand une nuit se termine
        viewModelScope.launch {
            var wasRunning = false
            live.collect { s -> if (wasRunning && !s.running) { refresh.value++; s.nightId?.let { selectedNight.value = it } }; wasRunning = s.running }
        }
    }

    fun startNight() = RecordingService.start(getApplication())
    fun stopNight() = RecordingService.stop(getApplication())
    fun updateSettings(f: (AppSettings) -> AppSettings) = viewModelScope.launch { nx.settings.update(f) }
    fun toast(m: String) { message.value = m }

    fun setFavorite(e: EventEntity, fav: Boolean) = viewModelScope.launch { repo.setFavorite(e, fav) }
    fun relabel(e: EventEntity, c: SoundClass?) = viewModelScope.launch {
        repo.relabel(e, c?.name); refresh.value++
        toast(if (c == null) "Classification d'origine rétablie" else "Merci : NX Sleep apprend de cette correction")
    }
    fun deleteEvent(e: EventEntity) = viewModelScope.launch { if (player.eventId == e.id) stopPlayback(); repo.deleteEvent(e); refresh.value++ }
    fun deleteNight(id: Long) = viewModelScope.launch { repo.deleteNight(id); if (selectedNight.value == id) selectedNight.value = null; toast("Nuit supprimée") }

    suspend fun eventsFor(nightId: Long) = nx.db.events().forNight(nightId)

    // ---------- Lecture audio ----------
    private var exo: ExoPlayer? = null
    val playerState = MutableStateFlow(PlayerState())
    private val player get() = playerState.value

    private fun exo(): ExoPlayer = exo ?: ExoPlayer.Builder(getApplication()).build().also { p ->
        exo = p
        p.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playerState.value = playerState.value.copy(playing = isPlaying) }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) playerState.value = playerState.value.copy(durationMs = p.duration.coerceAtLeast(0))
                if (state == Player.STATE_ENDED) { p.pause(); p.seekTo(0); playerState.value = playerState.value.copy(playing = false, positionMs = 0) }
            }
        })
        viewModelScope.launch {
            while (true) { delay(80); if (p.isPlaying) playerState.value = playerState.value.copy(positionMs = p.currentPosition) }
        }
    }

    fun play(e: EventEntity) {
        val path = e.clipPath ?: return
        if (!File(path).exists()) { toast("Extrait audio introuvable (supprimé par la rétention ?)"); return }
        if (live.value.running) { toast("Lecture désactivée pendant l'enregistrement de la nuit"); return }
        val p = exo()
        if (player.eventId == e.id) { if (p.isPlaying) p.pause() else p.play(); return }
        viewModelScope.launch {
            val env = withContext(Dispatchers.IO) { runCatching { com.nx.sleep.audio.Wav.envelope(com.nx.sleep.audio.Wav.read(File(path)).first, 90) }.getOrDefault(FloatArray(90)) }
            playerState.value = PlayerState(eventId = e.id, envelope = env)
            p.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path)))); p.prepare(); p.play()
        }
    }

    fun playFullNight(n: NightEntity, atMs: Long) {
        val path = n.audioPath ?: return
        val p = exo()
        playerState.value = PlayerState(eventId = -n.id)
        p.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path)))); p.prepare(); p.seekTo((atMs - n.startedAt).coerceAtLeast(0)); p.play()
    }

    fun seek(fraction: Float) { exo?.let { it.seekTo((it.duration * fraction).toLong()); playerState.value = playerState.value.copy(positionMs = it.currentPosition) } }
    fun skip(ms: Long) { exo?.let { it.seekTo((it.currentPosition + ms).coerceIn(0, it.duration.coerceAtLeast(0))) } }
    fun stopPlayback() { exo?.stop(); playerState.value = PlayerState() }

    // ---------- Calibration ----------
    val calibration = MutableStateFlow<Pair<Float, Double?>?>(null) // (progression, résultat)

    fun calibrate() = viewModelScope.launch(Dispatchers.IO) {
        val rate = 16000
        val rec = try {
            @Suppress("MissingPermission")
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                maxOf(AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), rate))
        } catch (e: Exception) { null }
        if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) { toast("Microphone indisponible"); return@launch }
        val levels = mutableListOf<Double>()
        val buf = ShortArray(1600)
        rec.startRecording()
        val frames = 80
        for (i in 0 until frames) {
            val n = rec.read(buf, 0, buf.size)
            if (n > 0) { var s = 0.0; for (k in 0 until n) s += buf[k].toDouble() * buf[k]; levels += 20 * log10(maxOf(1.0, sqrt(s / n)) / 32768) }
            calibration.value = (i + 1f) / frames to null
        }
        rec.stop(); rec.release()
        val floor = levels.sorted().let { it[(it.size * 0.2).toInt().coerceAtMost(it.size - 1)] }
        nx.settings.update { it.copy(calibratedFloorDb = floor) }
        calibration.value = 1f to floor
    }

    // ---------- Exports ----------
    fun exportCsv(reports: List<NightReport>, withEvents: Boolean) = viewModelScope.launch(Dispatchers.IO) {
        val ctx = getApplication<Application>()
        val dir = Share.exportsDir(ctx)
        val f = File(dir, "nx-sleep-nuits.csv").apply { writeText(CsvExporter.nights(reports)) }
        if (withEvents && reports.size == 1) {
            val ev = File(dir, "nx-sleep-evenements-${Fmt.isoDate(reports[0].startMs)}.csv").apply { writeText(CsvExporter.events(eventsFor(reports[0].night.id))) }
            withContext(Dispatchers.Main) { Share.share(ctx, ev, "text/csv", "Exporter les événements") }
        } else withContext(Dispatchers.Main) { Share.share(ctx, f, "text/csv", "Exporter en CSV") }
    }

    fun exportPdf(reports: List<NightReport>, title: String) = viewModelScope.launch(Dispatchers.IO) {
        val ctx = getApplication<Application>()
        val f = PdfExporter.write(ctx, reports, title, File(Share.exportsDir(ctx), "nx-sleep-rapport.pdf"))
        withContext(Dispatchers.Main) { Share.share(ctx, f, "application/pdf", "Exporter le rapport PDF") }
    }

    fun shareClip(e: EventEntity) {
        val path = e.clipPath ?: return
        val ctx = getApplication<Application>()
        val out = File(Share.exportsDir(ctx), "nx-sleep-${SoundClass.of(e.effectiveType).name.lowercase()}-${Fmt.isoDateTime(e.startMs).replace(':', '-')}.wav")
        File(path).copyTo(out, overwrite = true)
        Share.share(ctx, out, "audio/wav", "Exporter l'extrait")
    }

    fun backup(uri: Uri, includeAudio: Boolean) = viewModelScope.launch(Dispatchers.IO) {
        runCatching { Backup.export(getApplication(), nx.db, uri, includeAudio) }
            .onSuccess { toast("Sauvegarde créée ($it fichiers)") }.onFailure { toast("Échec de la sauvegarde : ${it.message}") }
    }

    fun restore(uri: Uri, onDone: () -> Unit) = viewModelScope.launch(Dispatchers.IO) {
        if (live.value.running) { toast("Arrêtez la nuit en cours avant de restaurer"); return@launch }
        runCatching { Backup.restore(getApplication(), nx.db, uri) }
            .onSuccess { withContext(Dispatchers.Main) { onDone() } }
            .onFailure { toast("Restauration impossible : ${it.message}") }
    }

    fun storage(): Pair<Long, Long> = repo.storageBytes()
    fun purgeAudio(days: Int) = viewModelScope.launch {
        val n = repo.applyRetention(days, settings.value.keepFavorites); toast("$n extraits supprimés"); refresh.value++
    }

    fun deleteAll() = viewModelScope.launch {
        nx.db.nights().all().forEach { repo.deleteNight(it.id) }
        toast("Toutes les données ont été supprimées")
    }

    override fun onCleared() { exo?.release(); super.onCleared() }
}
