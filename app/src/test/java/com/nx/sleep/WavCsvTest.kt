package com.nx.sleep

import com.nx.sleep.analysis.NightAnalyzer
import com.nx.sleep.audio.SoundClass
import com.nx.sleep.audio.Wav
import com.nx.sleep.data.EpochEntity
import com.nx.sleep.data.EventEntity
import com.nx.sleep.data.NightEntity
import com.nx.sleep.export.CsvExporter
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WavCsvTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun wavRoundTrip() {
        val pcm = ShortArray(16000) { ((it * 37) % 20000 - 10000).toShort() }
        val f = tmp.newFile("a.wav")
        Wav.write(f, pcm)
        assertEquals(44L + 32000, f.length())
        val (back, rate) = Wav.read(f)
        assertEquals(16000, rate)
        assertArrayEquals(pcm, back)
        val env = Wav.envelope(back, 50)
        assertEquals(50, env.size); assertTrue(env.all { it in 0f..1f })
    }

    @Test fun csvHasOneLinePerNightAndOnlyRealValues() {
        val start = 1_700_000_000_000L
        val n = NightEntity(id = 3, startedAt = start, endedAt = start + 3_600_000)
        val ep = List(120) { EpochEntity(0, 3, start + it * 30_000L, -50.0, -40.0, -60.0, 0.0, 0, null, 0.0) }
        val ev = listOf(EventEntity(nightId = 3, startMs = start + 60_000, endMs = start + 62_000, type = SoundClass.SNORE.name, confidence = 0.9, detail = "test, avec virgule", peakDb = -40.0, meanDb = -45.0, floorDb = -60.0))
        val r = NightAnalyzer.analyze(n, ep, ev)
        val csv = CsvExporter.nights(listOf(r)).trim().lines()
        assertEquals(2, csv.size)
        val cells = csv[1].split(",")
        assertEquals(csv[0].split(",").size, cells.size)
        assertEquals("", cells[4]) // score non estimable : cellule vide, pas de valeur inventée
        val evCsv = CsvExporter.events(ev).trim().lines()
        assertTrue(evCsv[1].contains("\"test, avec virgule\""))
    }
}
