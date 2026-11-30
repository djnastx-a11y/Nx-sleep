package com.nx.sleep

import com.nx.sleep.audio.BreathingRate
import com.nx.sleep.audio.Fft
import com.nx.sleep.audio.FrameAnalyzer
import com.nx.sleep.audio.NoiseFloor
import com.nx.sleep.audio.PcmRing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

class DspTest {
    @Test fun fftFindsSinePeak() {
        val fft = Fft(1024)
        val pcm = ShortArray(1024) { (10000 * sin(2 * PI * 1000 * it / 16000.0)).toInt().toShort() }
        val p = DoubleArray(512)
        fft.powerSpectrum(pcm, 0, 1024, p)
        val peak = p.indices.maxByOrNull { p[it] }!!
        assertEquals(64, peak) // 1000 Hz / (16000/1024)
    }

    @Test fun featuresSeparateLowToneFromWhiteNoise() {
        val a = FrameAnalyzer()
        val tone = ShortArray(1600) { (8000 * sin(2 * PI * 150 * it / 16000.0)).toInt().toShort() }
        val r = Random(3)
        val noise = ShortArray(1600) { (r.nextDouble() * 2 - 1).times(8000).toInt().toShort() }
        val ft = a.analyze(tone); val fn = a.analyze(noise)
        assertTrue("lowRatio tone ${ft.lowRatio}", ft.lowRatio > 0.8)
        assertTrue("lowRatio noise ${fn.lowRatio}", fn.lowRatio < 0.2)
        assertTrue("flatness noise ${fn.flatness} > tone ${ft.flatness}", fn.flatness > 0.4 && ft.flatness < 0.1)
        assertEquals(-15.0, ft.db, 1.5) // 8000/32768 → −12 dB crête, −15 dB RMS
    }

    @Test fun breathingRateOnSyntheticEnvelope() {
        for (bpm in listOf(8.0, 12.0, 15.0, 20.0, 24.0)) {
            val r = Random(bpm.toInt())
            val env = DoubleArray(600) { i -> val t = i / 10.0; 6 * maxOf(0.0, sin(2 * PI * t * bpm / 60)) + r.nextDouble() }
            val e = BreathingRate.estimate(env)
            assertNotNull("bpm $bpm", e)
            assertEquals("bpm $bpm", bpm, e!!.bpm, 0.8)
            assertTrue(e.confidence > 0.5)
        }
    }

    @Test fun breathingRateRejectsFlatOrRandomSignal() {
        assertNull(BreathingRate.estimate(DoubleArray(600) { 0.1 }))
        val r = Random(9)
        val e = BreathingRate.estimate(DoubleArray(600) { r.nextDouble() * 0.3 })
        assertNull(e)
    }

    @Test fun noiseFloorAbsorbsStationaryNoiseButNotBursts() {
        val f = NoiseFloor(-60.0)
        repeat(50) { f.update(-30.0) }
        assertTrue("short burst must not lift floor: ${f.value}", f.value < -59)
        repeat(20000) { f.update(-45.0) }
        assertTrue("stationary noise lifts floor slowly: ${f.value}", f.value > -50)
    }

    @Test fun ringReturnsRecentSamples() {
        val ring = PcmRing(100)
        ring.write(ShortArray(80) { it.toShort() }, 80)
        ring.write(ShortArray(80) { (80 + it).toShort() }, 80)
        val last = ring.read(150, 160)
        assertEquals(listOf<Short>(150, 151, 152, 153, 154, 155, 156, 157, 158, 159), last.toList())
        assertEquals(0, ring.read(0, 40).size) // écrasé
    }
}
