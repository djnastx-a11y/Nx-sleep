package com.nx.sleep

import com.nx.sleep.audio.EngineListener
import com.nx.sleep.audio.EpochData
import com.nx.sleep.audio.IrregularSilence
import com.nx.sleep.audio.RawEvent
import com.nx.sleep.audio.RecordingEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class RecordingEngineTest {
    private class Collect : EngineListener {
        val epochs = mutableListOf<EpochData>(); val events = mutableListOf<RawEvent>(); val irregular = mutableListOf<IrregularSilence>()
        override fun onEpoch(epoch: EpochData) { epochs += epoch }
        override fun onEvent(event: RawEvent) { events += event }
        override fun onIrregular(silence: IrregularSilence) { irregular += silence }
    }

    @Test fun detectsEachSnoreBurstAndProducesEpochs() {
        val s = Synth(1); val c = Collect()
        val engine = RecordingEngine(0L, 0.5f, -60.0, c)
        // 3 minutes : un ronflement de 1,4 s toutes les 4 s après 20 s de calme
        for (f in s.frames(180.0) { t -> s.noise(30.0) + if (t > 20) s.snore((t - 20) % 4.0, 1.4) else 0.0 }) engine.feedFrame(f)
        engine.finish()
        val expected = ((180 - 20) / 4.0).toInt()
        assertTrue("events ${c.events.size} ≈ $expected", abs(c.events.size - expected) <= 2)
        c.events.forEach { e ->
            assertTrue("durée ${e.durationSec}", e.durationSec in 0.8..2.2)
            assertTrue("son grave ${e.lowRatio}", e.lowRatio > 0.5)
            assertTrue("clip contient le pré-enregistrement", e.clip.size > e.pcm.size)
            assertEquals(20, e.fingerprint.size)
        }
        assertEquals(6, c.epochs.size)
        assertTrue(c.epochs.last().activity > 0.2)
    }

    @Test fun estimatesBreathingRateFromAudibleBreathing() {
        val s = Synth(2); val c = Collect()
        val engine = RecordingEngine(0L, 0.6f, -60.0, c)
        for (f in s.frames(240.0) { t -> s.breathingFrame(t, 14.0) }) engine.feedFrame(f)
        engine.finish()
        val bpms = c.epochs.drop(2).mapNotNull { it.bpm }
        assertTrue("au moins 4 époques avec respiration estimée (${c.epochs.map { it.bpm }})", bpms.size >= 4)
        bpms.forEach { assertEquals(14.0, it, 1.5) }
    }

    @Test fun flagsLongSilenceAfterRegularBreathingAsExperimentalIrregularity() {
        val s = Synth(3); val c = Collect()
        val engine = RecordingEngine(0L, 0.6f, -60.0, c)
        // 120 s de respiration régulière, 16 s de silence, puis un son fort (halètement), puis respiration
        for (f in s.frames(170.0) { t ->
            when {
                t < 120 -> s.breathingFrame(t, 15.0)
                t < 136 -> s.noise(30.0)
                t < 137.5 -> s.rustle(t - 136, 1.5, 9000.0)
                else -> s.breathingFrame(t, 15.0)
            }
        }) engine.feedFrame(f)
        engine.finish()
        assertEquals(1, c.irregular.size)
        val irr = c.irregular.first()
        assertTrue("début ≈ 120 s (${irr.startMs})", abs(irr.startMs - 120_000) < 6000)
        assertTrue(irr.endedWithLoudSound)
        assertTrue(irr.confidence < 0.7) // jamais présenté comme certain
    }

    @Test fun quietRoomProducesNoEvents() {
        val s = Synth(4); val c = Collect()
        val engine = RecordingEngine(0L, 1f, -60.0, c)
        for (f in s.frames(120.0) { s.noise(30.0) }) engine.feedFrame(f)
        engine.finish()
        assertEquals(0, c.events.size)
        assertEquals(0, c.irregular.size)
    }

    @Test fun stationaryFanIsAbsorbedIntoBackground() {
        val s = Synth(5); val c = Collect()
        val engine = RecordingEngine(0L, 0.5f, -60.0, c)
        // Un ventilateur démarre à 10 s (bruit large bande constant ~ −35 dBFS) et tourne 5 min
        for (f in s.frames(310.0) { t -> s.noise(30.0) + if (t > 10) s.noise(900.0) else 0.0 }) engine.feedFrame(f)
        engine.finish()
        val late = c.events.filter { it.startMs > 120_000 }
        assertTrue("le ventilateur ne doit plus générer d'événements après 2 min (${late.size})", late.size <= 1)
    }

    /** Nuit simulée de 8 h : vérifie la tenue dans la durée, le nombre d'époques et la mémoire. */
    @Test fun eightHourNightIsStableInTimeAndMemory() {
        val s = Synth(6); val c = object : EngineListener {
            var epochs = 0; var events = 0
            override fun onEpoch(epoch: EpochData) { epochs++ }
            override fun onEvent(event: RawEvent) { events++ }
        }
        val engine = RecordingEngine(0L, 0.5f, -60.0, c)
        val rt = Runtime.getRuntime()
        System.gc(); val before = rt.totalMemory() - rt.freeMemory()
        val t0 = System.nanoTime()
        var maxUsed = 0L
        var n = 0
        for (f in s.frames(8 * 3600.0) { t -> s.breathingFrame(t, 13.0, breathAmp = 70.0) + if ((t % 600) in 100.0..160.0) s.snore((t % 600 - 100) % 4.0, 1.3) else 0.0 }) {
            engine.feedFrame(f)
            if (++n % 36000 == 0) { System.gc(); maxUsed = maxOf(maxUsed, rt.totalMemory() - rt.freeMemory()) }
        }
        engine.finish()
        val secs = (System.nanoTime() - t0) / 1e9
        println("8h simulées en %.1f s · époques=%d · événements=%d · mémoire max=%d Mo".format(secs, c.epochs, c.events, maxUsed / 1048576))
        assertEquals(960, c.epochs)
        assertTrue("événements ${c.events}", c.events in 600..900) // 48 épisodes × 15 ronflements
        assertTrue("mémoire vivante stable (< 64 Mo d'écart, mesurée après GC)", maxUsed - before < 64L * 1048576)
        assertEquals(8 * 3600 * 1000L, engine.elapsedMs)
    }
}
