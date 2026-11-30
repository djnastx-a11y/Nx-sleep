package com.nx.sleep

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nx.sleep.analysis.NightAnalyzer
import com.nx.sleep.analysis.NightReport
import com.nx.sleep.audio.EngineListener
import com.nx.sleep.audio.EpochData
import com.nx.sleep.audio.EventClassifier
import com.nx.sleep.audio.IrregularSilence
import com.nx.sleep.audio.RawEvent
import com.nx.sleep.audio.RecordingEngine
import com.nx.sleep.audio.SoundClass
import com.nx.sleep.data.EpochEntity
import com.nx.sleep.data.EventEntity
import com.nx.sleep.data.NightEntity
import com.nx.sleep.data.NightStatus
import com.nx.sleep.recording.LiveDetection
import com.nx.sleep.recording.LiveState
import com.nx.sleep.settings.AppSettings
import com.nx.sleep.ui.PlayerState
import com.nx.sleep.ui.components.NxBackground
import com.nx.sleep.ui.screens.AnalysisScreen
import com.nx.sleep.ui.screens.AnalysisTab
import com.nx.sleep.ui.screens.HistoryScreen
import com.nx.sleep.ui.screens.HomeScreen
import com.nx.sleep.ui.screens.LibraryActions
import com.nx.sleep.ui.screens.LibraryScreen
import com.nx.sleep.ui.screens.OnboardingScreen
import com.nx.sleep.ui.screens.PermissionStatus
import com.nx.sleep.ui.screens.RecordingScreen
import com.nx.sleep.ui.screens.SettingsActions
import com.nx.sleep.ui.screens.SettingsScreen
import com.nx.sleep.ui.theme.NxTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Captures des écrans Compose rendus par le moteur graphique Android natif (Robolectric).
 * Les nuits affichées sont SIMULÉES : elles sont produites en passant un signal audio synthétique
 * dans le vrai moteur d'analyse (RecordingEngine + NightAnalyzer). Elles servent uniquement aux tests.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h832dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun shot(name: String, tall: Boolean = false, content: @Composable () -> Unit) {
        if (tall) RuntimeEnvironment.setQualifiers("w384dp-h2300dp-xxhdpi")
        rule.mainClock.autoAdvance = false
        rule.setContent { NxTheme { NxBackground { content() } } }
        rule.mainClock.advanceTimeBy(2500)
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test fun s01_onboarding() = shot("01_onboarding") { OnboardingScreen(PermissionStatus(), {}, {}, {}, {}) }
    @Test fun s02_home_empty() = shot("02_accueil_vide") { HomeScreen(emptyList(), LiveState(), AppSettings(), 0, {}, {}, {}, {}) }
    @Test fun s03_home() = shot("03_accueil") { HomeScreen(Sim.reports, LiveState(), AppSettings(smartAlarmEnabled = true), 0, {}, {}, {}, {}) }
    @Test fun s04_recording() = shot("04_nuit_en_cours") {
        RecordingScreen(Sim.live, false, {}, {}, nowProvider = { Sim.live.startedAt + 2 * 3_600_000 + 754_000 })
    }
    @Test fun s05_sleep() = shot("05_analyse_sommeil", tall = true) { AnalysisScreen(Sim.reports, Sim.reports.first().night.id, Sim.events, PlayerState(), {}, {}, AnalysisTab.SLEEP) }
    @Test fun s06_snore() = shot("06_analyse_ronflements", tall = true) { AnalysisScreen(Sim.reports, Sim.reports.first().night.id, Sim.events, PlayerState(), {}, {}, AnalysisTab.SNORE) }
    @Test fun s07_breath() = shot("07_analyse_respiration", tall = true) { AnalysisScreen(Sim.reports, Sim.reports.first().night.id, Sim.events, PlayerState(), {}, {}, AnalysisTab.BREATH) }
    @Test fun s08_library() = shot("08_bibliotheque") { LibraryScreen(Sim.events.filter { it.clipPath != null }.reversed(), PlayerState(), LibraryActions()) }
    @Test fun s09_history() = shot("09_historique", tall = true) { HistoryScreen(Sim.reports, {}, { _, _ -> }, {}) }
    @Test fun s10_settings() = shot("10_reglages", tall = true) {
        SettingsScreen(AppSettings(calibratedFloorDb = -61.2, smartAlarmEnabled = true), PermissionStatus(mic = true, notifications = true, healthAvailable = true),
            42_000_000L to 0L, null, false, SettingsActions())
    }
    @Test fun s11_icon() = shot("11_icone") {
        Box(Modifier.size(192.dp).clip(RoundedCornerShape(48.dp))) {
            Image(painterResource(R.drawable.ic_launcher_background), null, Modifier.size(192.dp))
            Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(192.dp))
        }
    }
}

/** Nuits simulées pour les captures (signal synthétique → moteur réel → analyse réelle). */
object Sim {
    private val day = 86_400_000L
    private val base = run {
        val c = java.util.Calendar.getInstance(); c.set(java.util.Calendar.HOUR_OF_DAY, 23); c.set(java.util.Calendar.MINUTE, 12); c.set(java.util.Calendar.SECOND, 0)
        c.timeInMillis - day
    }

    private fun simulate(id: Long, start: Long, hours: Double, seed: Int, snoreLevel: Double): Triple<NightEntity, List<EpochEntity>, List<EventEntity>> {
        val s = Synth(seed)
        val epochs = mutableListOf<EpochEntity>(); val events = mutableListOf<EventEntity>()
        val clf = EventClassifier(null)
        var eid = id * 100_000
        val engine = RecordingEngine(start, 0.55f, -60.0, object : EngineListener {
            override fun onEpoch(epoch: EpochData) { epochs += EpochEntity(0, id, epoch.startMs, epoch.meanDb, epoch.peakDb, epoch.floorDb, epoch.activity, epoch.events, epoch.bpm, epoch.bpmConfidence) }
            override fun onEvent(event: RawEvent) {
                val c = clf.classify(event.pcm, event.lowRatio, event.flatness, event.durationSec, null)
                val type = if (event.lowRatio > 0.55 && event.durationSec >= 0.8) SoundClass.SNORE else if (event.durationSec < 1.0) SoundClass.MOVEMENT else c.type
                events += EventEntity(++eid, id, event.startMs, event.endMs, type.name, if (type == SoundClass.SNORE) 0.82 else 0.6, null,
                    event.peakDb, event.meanDb, event.floorDb, clipPath = "/sim/$eid.wav")
            }
            override fun onIrregular(silence: IrregularSilence) {
                events += EventEntity(++eid, id, silence.startMs, silence.endMs, SoundClass.IRREGULAR.name, silence.confidence, "Silence suivi d'un son fort (expérimental)", 0.0, 0.0, 0.0)
            }
        })
        val total = hours * 3600
        for (f in s.frames(total) { t ->
            val m = t / 60
            when {
                m < 18 -> s.breathingFrame(t, 16.0, breathAmp = 60.0) + if ((t % 47) < 0.6) s.rustle(t % 47, 0.6, 4000.0) else 0.0
                (m % 90) in 40.0..70.0 -> s.breathingFrame(t, 13.0, breathAmp = 50.0) + s.snore((t % 4.2), 1.5, snoreLevel * (1 + 0.6 * kotlin.math.sin(t / 300)))
                m in 200.0..203.0 -> s.rustle(t % 5, 2.0, 5000.0) + s.noise(40.0)
                m in 300.0..300.4 -> s.noise(30.0)
                else -> s.breathingFrame(t, 13.5, breathAmp = 60.0)
            }
        }) engine.feedFrame(f)
        engine.finish()
        return Triple(NightEntity(id, start, start + (total * 1000).toLong(), NightStatus.COMPLETE, lastHeartbeat = start), epochs, events)
    }

    private val nights by lazy {
        listOf(simulate(1, base, 7.6, 11, 900.0), simulate(2, base - day + 1_500_000, 6.9, 12, 1600.0), simulate(3, base - 2 * day - 900_000, 7.2, 13, 500.0))
    }
    val reports: List<NightReport> by lazy { nights.map { NightAnalyzer.analyze(it.first, it.second, it.third) } }
    val events: List<EventEntity> by lazy { nights.first().third }
    val live by lazy {
        LiveState(running = true, nightId = 9, startedAt = base, levelDb = -48.0, floorDb = -61.0, active = true,
            levels = List(160) { i -> (0.15f + 0.6f * kotlin.math.abs(kotlin.math.sin(i / 6.0)).toFloat() * if (i % 40 < 14) 1f else 0.2f) },
            counts = mapOf(SoundClass.SNORE to 37, SoundClass.COUGH to 2, SoundClass.MOVEMENT to 11, SoundClass.SPEECH to 1),
            lastDetection = LiveDetection(SoundClass.SNORE, base + 2 * 3_600_000 + 700_000, 0.86, null), bpm = 13.4, bpmConfidence = 0.7, modelLoaded = true,
            alarmTarget = base + 8 * 3_600_000, alarmWindowStart = base + 7 * 3_600_000 + 1_800_000)
    }
}
