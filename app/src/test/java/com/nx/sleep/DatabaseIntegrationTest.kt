package com.nx.sleep

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nx.sleep.audio.SoundClass
import com.nx.sleep.audio.Wav
import com.nx.sleep.data.EpochEntity
import com.nx.sleep.data.EventEntity
import com.nx.sleep.data.NightEntity
import com.nx.sleep.data.NightRepository
import com.nx.sleep.data.NightStatus
import com.nx.sleep.data.NxDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class DatabaseIntegrationTest {
    private lateinit var db: NxDatabase
    private lateinit var repo: NightRepository
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ctx, NxDatabase::class.java).allowMainThreadQueries().build()
        repo = NightRepository(ctx, db)
    }
    @After fun tearDown() = db.close()

    @Test fun interruptedNightIsRecoveredWithItsData() = runTest {
        val start = System.currentTimeMillis() - 3 * 3_600_000
        val id = db.nights().insert(NightEntity(startedAt = start, lastHeartbeat = start + 2 * 3_600_000))
        db.epochs().insertAll(List(240) { EpochEntity(0, id, start + it * 30_000L, -50.0, -40.0, -60.0, 0.05, 0, 14.0, 0.6) })
        db.events().insert(EventEntity(nightId = id, startMs = start + 600_000, endMs = start + 601_500, type = "SNORE", confidence = 0.8, detail = null, peakDb = -40.0, meanDb = -44.0, floorDb = -60.0))
        // Service toujours actif : rien ne doit être touché
        assertEquals(0, repo.recoverInterrupted(isServiceRunning = true))
        assertEquals(NightStatus.RECORDING, db.nights().get(id)!!.status)
        // Après un arrêt brutal
        assertEquals(1, repo.recoverInterrupted(isServiceRunning = false))
        val n = db.nights().get(id)!!
        assertEquals(NightStatus.RECOVERED, n.status)
        assertEquals(start + 2 * 3_600_000, n.endedAt)
        val r = repo.report(id)!!
        assertEquals(120, r.durationMin)
        assertEquals(1, r.snore.events)
        assertEquals(1, db.nights().observeFinished().first().size)
    }

    @Test fun retentionDeletesOldClipsButKeepsFavoritesAndStats() = runTest {
        val old = System.currentTimeMillis() - 40 * 86_400_000L
        val id = db.nights().insert(NightEntity(startedAt = old, endedAt = old + 3_600_000, status = NightStatus.COMPLETE))
        fun clip(name: String) = File(repo.clipsDir, name).also { Wav.write(it, ShortArray(1600)) }
        val a = clip("a.wav"); val b = clip("b.wav")
        db.events().insert(EventEntity(nightId = id, startMs = old + 1000, endMs = old + 2000, type = "SNORE", confidence = 0.8, detail = null, peakDb = -40.0, meanDb = -44.0, floorDb = -60.0, clipPath = a.path))
        db.events().insert(EventEntity(nightId = id, startMs = old + 5000, endMs = old + 6000, type = "COUGH", confidence = 0.8, detail = null, peakDb = -40.0, meanDb = -44.0, floorDb = -60.0, clipPath = b.path, favorite = true))
        assertEquals(1, repo.applyRetention(30, keepFavorites = true))
        assertFalse(a.exists()); assertTrue(b.exists())
        val ev = db.events().forNight(id)
        assertEquals(2, ev.size) // les statistiques restent
        assertNull(ev.first { it.type == "SNORE" }.clipPath)
        assertNotNull(ev.first { it.type == "COUGH" }.clipPath)
    }

    @Test fun relabelFavoriteDeleteAndCascade() = runTest {
        val id = db.nights().insert(NightEntity(startedAt = 1000, endedAt = 5000, status = NightStatus.COMPLETE))
        val f = File(repo.clipsDir, "c.wav").also { Wav.write(it, ShortArray(800)) }
        val eid = db.events().insert(EventEntity(nightId = id, startMs = 1000, endMs = 2000, type = "SNORE", confidence = 0.7, detail = null, peakDb = -40.0, meanDb = -44.0, floorDb = -60.0, clipPath = f.path, fingerprint = "0.1,0.2"))
        val e = db.events().get(eid)!!
        repo.relabel(e, SoundClass.AMBIENT.name)
        assertEquals("AMBIENT", db.events().get(eid)!!.effectiveType)
        assertEquals(1, db.events().corrections().size)
        repo.setFavorite(db.events().get(eid)!!, true)
        assertTrue(db.events().observeWithClips().first().first().favorite)
        repo.deleteNight(id)
        assertFalse(f.exists())
        assertNull(db.events().get(eid))
    }
}
