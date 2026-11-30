package com.nx.sleep

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.uiautomator.UiDevice
import com.nx.sleep.audio.Wav
import com.nx.sleep.data.NightStatus
import com.nx.sleep.recording.AacWriter
import com.nx.sleep.recording.RecordingService
import com.nx.sleep.recording.RecordingState
import com.nx.sleep.settings.RecordMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class DeviceTests {
    @get:Rule val perms: GrantPermissionRule = if (Build.VERSION.SDK_INT >= 33)
        GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
    else GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO)

    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.targetContext
    private val app get() = ctx.applicationContext as NxSleepApp

    private fun waitFor(timeoutMs: Long, cond: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) { if (cond()) return true; Thread.sleep(250) }
        return cond()
    }

    private fun play(file: File): Long {
        val latch = CountDownLatch(1); var duration = -1L; var error: Exception? = null
        inst.runOnMainSync {
            val p = com.nx.sleep.ui.Players.build(ctx)
            p.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_READY) { duration = p.duration; p.release(); latch.countDown() } }
                override fun onPlayerError(e: androidx.media3.common.PlaybackException) { error = e; p.release(); latch.countDown() }
            })
            p.setMediaItem(MediaItem.fromUri(Uri.fromFile(file))); p.volume = 0f; p.prepare(); p.play()
        }
        assertTrue(latch.await(20, TimeUnit.SECONDS))
        error?.let { throw it }
        return duration
    }

    @Test fun a_wavClipPlaysBack() {
        val f = File(ctx.cacheDir, "t.wav")
        Wav.write(f, ShortArray(16000 * 3) { (6000 * sin(2 * PI * 220 * it / 16000)).toInt().toShort() })
        val d = play(f)
        assertTrue("durée $d", d in 2800..3200)
    }

    @Test fun b_aacAdtsFullNightFileIsPlayableEvenWithoutClosing() {
        val f = File(ctx.cacheDir, "t.aac").apply { delete() }
        val w = AacWriter(f, 16000, 32000)
        val frame = ShortArray(1600)
        for (k in 0 until 100) { for (i in frame.indices) frame[i] = (5000 * sin(2 * PI * 330 * (k * 1600 + i) / 16000)).toInt().toShort(); w.write(frame, frame.size) }
        w.flush() // simulation d'un arrêt brutal : pas de close()
        assertTrue(f.length() > 10_000)
        val d = play(f)
        assertTrue("durée ADTS $d", d in 8000..11000)
        w.close()
    }

    @Test fun c_fullNightServiceKeepsRecordingWithScreenLocked() {
        runBlocking { app.settings.update { it.copy(recordMode = RecordMode.FULL, onboardingDone = true) } }
        val device = UiDevice.getInstance(inst)
        RecordingService.start(ctx)
        assertTrue("le service démarre", waitFor(20_000) { RecordingState.state.value.running })
        val nightId = RecordingState.state.value.nightId!!
        assertTrue("micro ouvert", RecordingState.state.value.micOk)
        device.sleep() // écran verrouillé
        Thread.sleep(65_000)
        assertTrue("toujours en cours écran verrouillé", RecordingState.state.value.running)
        device.wakeUp()
        val epochs = runBlocking { app.db.epochs().forNight(nightId) }
        assertTrue("au moins 2 époques de 30 s enregistrées (${epochs.size})", epochs.size >= 2)
        RecordingService.stop(ctx)
        assertTrue("arrêt propre", waitFor(30_000) { !RecordingState.state.value.running && runBlocking { app.db.nights().get(nightId)!!.status == NightStatus.COMPLETE } })
        val n = runBlocking { app.db.nights().get(nightId)!! }
        assertNotNull(n.endedAt)
        val audio = File(n.audioPath!!)
        assertTrue("fichier AAC de la nuit (${audio.length()} o)", audio.length() > 50_000)
        val d = play(audio); assertTrue("durée de la nuit intégrale $d", d > 55_000)
        val report = runBlocking { app.repository.report(nightId)!! }
        assertTrue("durée rapport ${report.durationMin}", report.durationMin >= 1)
        runBlocking { app.settings.update { it.copy(recordMode = RecordMode.EVENTS) } }
    }

    @Test fun d_backupAndRestoreRoundTrip() {
        val before = runBlocking { app.db.nights().all().size }
        val f = File(ctx.cacheDir, "backup.zip")
        val n = com.nx.sleep.export.Backup.export(ctx, app.db, Uri.fromFile(f), includeAudio = true)
        assertTrue(n >= 1 && f.length() > 0)
        val fresh = com.nx.sleep.data.NxDatabase.create(ctx)
        com.nx.sleep.export.Backup.restore(ctx, fresh, Uri.fromFile(f))
        val reopened = com.nx.sleep.data.NxDatabase.create(ctx)
        assertEquals(before, runBlocking { reopened.nights().all().size })
        reopened.close()
    }
}
