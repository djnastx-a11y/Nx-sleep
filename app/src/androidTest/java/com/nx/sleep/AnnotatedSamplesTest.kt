package com.nx.sleep

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nx.sleep.audio.EventClassifier
import com.nx.sleep.audio.FrameAnalyzer
import com.nx.sleep.audio.SoundClass
import com.nx.sleep.audio.Wav
import com.nx.sleep.audio.YamnetModel
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Classification réelle (YAMNet + LiteRT sur l'appareil) d'échantillons annotés ESC-50 (CC BY-NC 3.0).
 * Mesure le rappel par classe et le taux de faux « ronflements » sur des sons parasites.
 */
@RunWith(AndroidJUnit4::class)
class AnnotatedSamplesTest {
    @Test fun yamnetFusionOnAnnotatedSamples() {
        val inst = InstrumentationRegistry.getInstrumentation()
        val model = YamnetModel.load(inst.targetContext)
        assertNotNull("le modèle YAMNet doit se charger", model)
        val clf = EventClassifier(model)
        val assets = inst.context.assets
        val rows = assets.open("esc50/labels.csv").bufferedReader().readLines().drop(1).filter { it.isNotBlank() }
        val confusion = HashMap<String, HashMap<SoundClass, Int>>()
        val fa = FrameAnalyzer()
        var timeMs = 0L
        for (row in rows) {
            val (file, category, expected) = row.split(",")
            val (pcm, _) = Wav.parse(assets.open("esc50/$file").readBytes())
            var low = 0.0; var flat = 0.0; var n = 0
            var i = 0; while (i + 1600 <= pcm.size) { val f = fa.analyze(pcm, i, 1600); low += f.lowRatio; flat += f.flatness; n++; i += 1600 }
            val t0 = System.nanoTime()
            val c = clf.classify(pcm, low / n, flat / n, pcm.size / 16000.0, null)
            timeMs += (System.nanoTime() - t0) / 1_000_000
            confusion.getOrPut(expected) { HashMap() }.merge(c.type, 1, Int::plus)
            Log.i("NxSleepEval", "$file [$category] → ${c.type} (${"%.2f".format(c.confidence)}) ${c.detail ?: ""}")
        }
        fun recall(k: String, c: SoundClass) = (confusion[k]?.get(c) ?: 0).toDouble() / (confusion[k]?.values?.sum() ?: 1)
        val snoreFalse = (confusion["OTHER"]?.get(SoundClass.SNORE) ?: 0).toDouble() / (confusion["OTHER"]?.values?.sum() ?: 1)
        val report = buildString {
            appendLine("NX Sleep — évaluation YAMNet sur ${rows.size} échantillons annotés (ESC-50)")
            for ((k, v) in confusion) appendLine("$k : $v")
            appendLine("Rappel ronflement = %.2f, respiration = %.2f, toux = %.2f".format(recall("SNORE", SoundClass.SNORE), recall("BREATHING", SoundClass.BREATHING), recall("COUGH", SoundClass.COUGH)))
            appendLine("Faux ronflements sur sons parasites = %.2f".format(snoreFalse))
            appendLine("Temps moyen de classification : ${timeMs / rows.size} ms par événement de 5 s")
        }
        Log.i("NxSleepEval", report)
        val out = File(inst.targetContext.getExternalFilesDir(null), "test-results").apply { mkdirs() }
        File(out, "classification.txt").writeText(report)
        assertTrue(report, recall("SNORE", SoundClass.SNORE) >= 0.75)
        assertTrue(report, recall("COUGH", SoundClass.COUGH) >= 0.6)
        assertTrue(report, snoreFalse <= 0.25)
    }
}
