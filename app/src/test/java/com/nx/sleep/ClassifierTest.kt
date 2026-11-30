package com.nx.sleep

import com.nx.sleep.audio.AudioModel
import com.nx.sleep.audio.EventClassifier
import com.nx.sleep.audio.LabeledFingerprint
import com.nx.sleep.audio.SoundClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Logique de fusion, avec un modèle factice dont on contrôle les scores AudioSet. */
class ClassifierTest {
    private val labels = listOf("Speech", "Snoring", "Breathing", "Cough", "Television", "Music", "Mechanical fan", "Rustle", "Snort", "Gasp")
    private fun model(vararg scores: Pair<String, Float>) = object : AudioModel {
        override val labels = this@ClassifierTest.labels
        override fun scores(window: FloatArray) = FloatArray(labels.size) { i -> scores.firstOrNull { it.first == labels[i] }?.second ?: 0f }
    }
    private val pcm = ShortArray(32000) { (it % 50 * 100).toShort() }

    @Test fun snoringWins() {
        val c = EventClassifier(model("Snoring" to 0.4f, "Breathing" to 0.3f)).classify(pcm, 0.7, 0.1, 1.5, null)
        assertEquals(SoundClass.SNORE, c.type); assertTrue(c.usedModel)
    }

    @Test fun snoreWeightTipsCloseCallsTowardSnoring() {
        // Snoring 0.25 × 1,5 = 0,375 > Breathing 0,3
        assertEquals(SoundClass.SNORE, EventClassifier(model("Snoring" to 0.25f, "Breathing" to 0.3f)).classify(pcm, 0.7, 0.1, 1.5, null).type)
        assertEquals(SoundClass.BREATHING, EventClassifier(model("Snoring" to 0.1f, "Breathing" to 0.5f)).classify(pcm, 0.5, 0.3, 2.0, null).type)
    }

    @Test fun speechFromTelevisionIsAmbientNotSpeech() {
        val c = EventClassifier(model("Speech" to 0.6f, "Television" to 0.2f)).classify(pcm, 0.3, 0.3, 3.0, null)
        assertEquals(SoundClass.AMBIENT, c.type)
        val p = EventClassifier(model("Speech" to 0.6f)).classify(pcm, 0.3, 0.3, 3.0, null)
        assertEquals(SoundClass.SPEECH, p.type)
    }

    @Test fun fanAndMusicAreAmbient() {
        assertEquals(SoundClass.AMBIENT, EventClassifier(model("Mechanical fan" to 0.5f)).classify(pcm, 0.4, 0.8, 5.0, null).type)
        val m = EventClassifier(model("Music" to 0.7f)).classify(pcm, 0.4, 0.3, 5.0, null)
        assertEquals(SoundClass.AMBIENT, m.type); assertEquals("Musique", m.detail)
    }

    @Test fun lowModelScoresFallBackToCautiousRules() {
        val c = EventClassifier(model("Snoring" to 0.02f)).classify(pcm, 0.3, 0.3, 2.0, null)
        assertEquals(SoundClass.UNKNOWN, c.type)
        assertTrue(c.confidence < 0.3)
    }

    @Test fun withoutModelThresholdAloneIsNeverConfidentSnoring() {
        val c = EventClassifier(null).classify(pcm, 0.8, 0.1, 1.5, null)
        assertEquals(SoundClass.SNORE, c.type)
        assertFalse(c.usedModel)
        assertTrue("confiance faible sans IA", c.confidence <= 0.35)
    }

    @Test fun userCorrectionsOverrideNearbyFingerprints() {
        val clf = EventClassifier(model("Snoring" to 0.5f))
        val fp = DoubleArray(20) { 0.1 }
        clf.personal = List(3) { LabeledFingerprint(DoubleArray(20) { 0.1 + it * 0.001 }, SoundClass.AMBIENT) }
        val c = clf.classify(pcm, 0.7, 0.1, 1.5, fp)
        assertEquals(SoundClass.AMBIENT, c.type)
        // Une empreinte éloignée n'est pas affectée
        val far = clf.classify(pcm, 0.7, 0.1, 1.5, DoubleArray(20) { 3.0 })
        assertEquals(SoundClass.SNORE, far.type)
    }
}
