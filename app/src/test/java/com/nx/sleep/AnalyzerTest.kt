package com.nx.sleep

import com.nx.sleep.analysis.EpochState
import com.nx.sleep.analysis.NightAnalyzer
import com.nx.sleep.audio.Intensity
import com.nx.sleep.audio.SoundClass
import com.nx.sleep.data.EpochEntity
import com.nx.sleep.data.EventEntity
import com.nx.sleep.data.NightEntity
import com.nx.sleep.data.NightStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalyzerTest {
    private val start = 1_700_000_000_000L
    private fun night(hours: Double) = NightEntity(id = 1, startedAt = start, endedAt = start + (hours * 3_600_000).toLong(), status = NightStatus.COMPLETE)
    private fun epochs(hours: Double, activity: (Int) -> Double = { 0.02 }, bpm: Double? = 14.0) =
        List((hours * 120).toInt()) { i -> EpochEntity(i.toLong() + 1, 1, start + i * 30_000L, -55.0, -40.0, -60.0, activity(i), 0, bpm, if (bpm != null) 0.7 else 0.0) }
    private fun ev(atMin: Double, type: SoundClass, dur: Double = 1.5, above: Double = 15.0) =
        EventEntity(nightId = 1, startMs = start + (atMin * 60_000).toLong(), endMs = start + (atMin * 60_000 + dur * 1000).toLong(), type = type.name,
            confidence = 0.8, detail = null, peakDb = -60 + above, meanDb = -60 + above - 3, floorDb = -60.0)

    @Test fun calmNightGetsScoreOnsetAndNoWakeUps() {
        // 20 premières minutes agitées (mouvements), puis calme pendant 7 h 40
        val events = (0 until 20).flatMap { m -> listOf(ev(m + 0.1, SoundClass.MOVEMENT, 0.5), ev(m + 0.6, SoundClass.MOVEMENT, 0.5)) }
        val r = NightAnalyzer.analyze(night(8.0), epochs(8.0, { if (it < 40) 0.4 else 0.02 }), events)
        assertNotNull(r.sleepOnsetMs)
        assertTrue("latence ${r.latencyMin}", r.latencyMin!! in 18..25)
        assertEquals(0, r.wakeUps.size)
        assertNotNull(r.sleepScore)
        assertTrue("score ${r.sleepScore}", r.sleepScore!! >= 75)
        assertTrue(r.calmPct > 90)
        assertEquals(EpochState.AGITATED, r.segments.first().state)
    }

    @Test fun shortNightHasNoScore() {
        val r = NightAnalyzer.analyze(night(2.0), epochs(2.0), emptyList())
        assertNull(r.sleepScore)
        assertTrue(r.scoreReason.contains("trop courte"))
    }

    @Test fun incompleteRecordingHasNoScore() {
        val r = NightAnalyzer.analyze(night(8.0), epochs(3.0), emptyList())
        assertNull(r.sleepScore)
        assertTrue(r.dataQuality < 0.5)
    }

    @Test fun wakeUpsDetectedInTheMiddleOfTheNight() {
        val events = listOf(180.0, 300.0).flatMap { m -> (0 until 4).flatMap { k -> listOf(ev(m + k * 0.5, SoundClass.MOVEMENT, 0.4), ev(m + k * 0.5 + 0.2, SoundClass.SPEECH, 0.8)) } }
        val r = NightAnalyzer.analyze(night(7.0), epochs(7.0), events)
        assertEquals(2, r.wakeUps.size)
    }

    @Test fun snoreStatsAndSeverity() {
        val events = (0 until 100).map { ev(60 + it * 0.1, SoundClass.SNORE, 1.5, if (it < 50) 8.0 else if (it < 80) 16.0 else 26.0) } +
            ev(200.0, SoundClass.SNORE, 2.0).copy(userLabel = SoundClass.AMBIENT.name) // corrigé par l'utilisateur → exclu
        val r = NightAnalyzer.analyze(night(8.0), epochs(8.0), events)
        assertEquals(100, r.snore.events)
        assertEquals(150.0, r.snore.totalSec, 0.5)
        assertEquals(50, r.snore.countBySeverity[Intensity.LIGHT])
        assertEquals(30, r.snore.countBySeverity[Intensity.MODERATE])
        assertEquals(20, r.snore.countBySeverity[Intensity.LOUD])
        assertTrue(r.snore.score in 1..10)
        assertEquals(5, r.snore.loudest.size)
        assertTrue(r.snore.loudest.all { it.aboveFloorDb >= 26 })
    }

    @Test fun breathingStatsRequireEnoughSignal() {
        val ok = NightAnalyzer.analyze(night(8.0), epochs(8.0), emptyList())
        assertEquals(14.0, ok.breathing.medianBpm!!, 0.01)
        assertTrue(ok.breathing.coverage > 0.99)
        assertNotNull(ok.breathing.regularity)
        val none = NightAnalyzer.analyze(night(8.0), epochs(8.0, bpm = null), emptyList())
        assertNull(none.breathing.medianBpm)
        assertNull(none.breathing.regularity)
        assertEquals(0.0, none.breathing.confidence, 0.0)
    }

    @Test fun irregularitiesAreCountedButNeverInfluenceScore() {
        val irr = (1..5).map { ev(100.0 + it * 30, SoundClass.IRREGULAR, 12.0, 0.0) }
        val a = NightAnalyzer.analyze(night(8.0), epochs(8.0), emptyList())
        val b = NightAnalyzer.analyze(night(8.0), epochs(8.0), irr)
        assertEquals(5, b.breathing.irregularities.size)
        assertEquals(a.sleepScore, b.sleepScore)
    }

    @Test fun scheduleRegularity() {
        val regular = (0 until 5).map { NightEntity(startedAt = start + it * 86_400_000L) }
        assertEquals(100, NightAnalyzer.scheduleRegularity(regular))
        assertNull(NightAnalyzer.scheduleRegularity(regular.take(2)))
        val irregular = (0 until 5).map { NightEntity(startedAt = start + it * 86_400_000L + (if (it % 2 == 0) 0 else 3 * 3_600_000L)) }
        assertTrue(NightAnalyzer.scheduleRegularity(irregular)!! < 20)
    }
}
