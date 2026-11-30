package com.nx.sleep.audio

import kotlin.math.max
import kotlin.math.sqrt

/** Modèle de classification audio : renvoie les 521 scores AudioSet pour une fenêtre de 15 600 échantillons. */
interface AudioModel {
    val labels: List<String>
    fun scores(window: FloatArray): FloatArray
    fun close() {}
}

data class Classification(
    val type: SoundClass,
    val confidence: Double,
    val detail: String?,
    val groups: Map<String, Double>,
    val usedModel: Boolean,
)

/** Exemple étiqueté par l'utilisateur (correction), utilisé pour personnaliser la classification. */
data class LabeledFingerprint(val vector: DoubleArray, val label: SoundClass)

/**
 * Classification d'un événement sonore : YAMNet (AudioSet, Apache 2.0) sur les fenêtres les plus énergétiques,
 * fusionné avec des règles acoustiques et avec les corrections de l'utilisateur.
 * Un simple dépassement de seuil ne suffit jamais à conclure « ronflement ».
 */
class EventClassifier(private val model: AudioModel?) {
    private val groupNames: Map<String, List<String>> = mapOf(
        "snore" to listOf("Snoring", "Snort"),
        "breath" to listOf("Breathing", "Gasp", "Wheeze", "Pant", "Sigh"),
        "cough" to listOf("Cough", "Throat clearing", "Sneeze"),
        "speech" to listOf("Speech", "Conversation", "Narration, monologue", "Whispering", "Laughter", "Babbling"),
        "media" to listOf("Music", "Television", "Radio", "Speech synthesizer", "Musical instrument"),
        "movement" to listOf("Rustle", "Creak", "Squeak", "Thump, thud", "Shuffle", "Walk, footsteps", "Door", "Knock", "Tap",
            "Clatter", "Crumpling, crinkling", "Zipper (clothing)", "Scratch", "Rub"),
        "ambient" to listOf("Mechanical fan", "Air conditioning", "Vehicle", "Traffic noise, roadway noise", "Car", "Engine",
            "Rain", "Rain on surface", "Wind", "Wind noise (microphone)", "White noise", "Pink noise", "Hum", "Dog", "Bark",
            "Cat", "Meow", "Purr", "Bird", "Insect", "Cricket", "Water", "Clock", "Tick", "Tick-tock", "Siren", "Aircraft"),
    )
    private val frenchDetail = mapOf(
        "Television" to "Télévision", "Music" to "Musique", "Radio" to "Radio", "Mechanical fan" to "Ventilateur",
        "Air conditioning" to "Climatisation", "Vehicle" to "Circulation", "Traffic noise, roadway noise" to "Circulation",
        "Car" to "Voiture", "Rain" to "Pluie", "Wind" to "Vent", "Dog" to "Chien", "Bark" to "Chien", "Cat" to "Chat",
        "Meow" to "Chat", "Purr" to "Chat", "Siren" to "Sirène", "Clock" to "Horloge", "Snort" to "Reniflement",
        "Gasp" to "Halètement", "Sneeze" to "Éternuement", "Throat clearing" to "Raclement de gorge", "Laughter" to "Rire",
        "Whispering" to "Chuchotement", "Sigh" to "Soupir", "Door" to "Porte", "Walk, footsteps" to "Pas",
    )
    private val groupIdx: Map<String, IntArray> = model?.let { m ->
        val index = m.labels.withIndex().associate { it.value to it.index }
        groupNames.mapValues { (_, names) -> names.mapNotNull { index[it] }.toIntArray() }
    } ?: emptyMap()

    @Volatile var personal: List<LabeledFingerprint> = emptyList()

    /**
     * @param pcm audio de l'événement (16 kHz mono)
     * @param lowRatio part d'énergie grave moyenne
     * @param flatness planéité spectrale moyenne
     * @param durationSec durée de l'événement
     */
    fun classify(pcm: ShortArray, lowRatio: Double, flatness: Double, durationSec: Double, fingerprint: DoubleArray?): Classification {
        val base = if (model != null && pcm.size >= 4000) classifyWithModel(pcm, lowRatio, flatness, durationSec)
        else dspOnly(lowRatio, flatness, durationSec)
        return applyPersonal(base, fingerprint)
    }

    private fun classifyWithModel(pcm: ShortArray, lowRatio: Double, flatness: Double, dur: Double): Classification {
        val m = model!!
        val win = 15600
        val padded = if (pcm.size < win) ShortArray(win).also { pcm.copyInto(it, (win - pcm.size) / 2) } else pcm
        val starts = (0..max(0, padded.size - win) step 8000).toList().ifEmpty { listOf(0) }
        // Fenêtres les plus énergétiques d'abord, au plus 6 (borne la consommation)
        val ranked = starts.sortedByDescending { s ->
            var e = 0.0; var i = s; while (i < s + win) { val v = padded[i].toDouble(); e += v * v; i += 4 }; e
        }.take(6)
        val acc = DoubleArray(m.labels.size)
        val buf = FloatArray(win)
        for (s in ranked) {
            for (i in 0 until win) buf[i] = padded[s + i] / 32768f
            val out = m.scores(buf)
            for (i in acc.indices) acc[i] += out[i].toDouble()
        }
        for (i in acc.indices) acc[i] /= ranked.size
        val groups = groupIdx.mapValues { (_, ids) -> ids.sumOf { acc[it] } }.toMutableMap()
        groups["snore"] = (groups["snore"] ?: 0.0) * 1.5 // calibré sur ESC-50 : rappel ronflement 40/40, 3/40 respirations confondues
        val best = groups.maxByOrNull { it.value }!!
        val total = groups.values.sum() + 1e-6
        val topLabel = groupIdx[best.key]?.maxByOrNull { acc[it] }?.let { m.labels[it] }
        val detail = topLabel?.let { frenchDetail[it] }
        if (best.value < 0.12) {
            val dsp = dspOnly(lowRatio, flatness, dur)
            return dsp.copy(groups = groups, confidence = dsp.confidence * 0.8)
        }
        val type = when (best.key) {
            "snore" -> SoundClass.SNORE
            "breath" -> SoundClass.BREATHING
            "cough" -> SoundClass.COUGH
            "speech" -> if ((groups["media"] ?: 0.0) >= 0.15) SoundClass.AMBIENT else SoundClass.SPEECH
            "media" -> SoundClass.AMBIENT
            "movement" -> SoundClass.MOVEMENT
            else -> SoundClass.AMBIENT
        }
        val conf = (best.value / total) * minOf(1.0, best.value / 0.35)
        val d = if (type == SoundClass.AMBIENT && best.key == "speech") "Télévision / radio probable" else detail
        return Classification(type, conf.coerceIn(0.05, 0.99), d, groups, true)
    }

    /** Repli sans modèle : règles acoustiques prudentes, confiance volontairement faible. */
    private fun dspOnly(lowRatio: Double, flatness: Double, dur: Double): Classification {
        val type = when {
            lowRatio > 0.6 && flatness < 0.35 && dur in 0.4..4.5 -> SoundClass.SNORE
            flatness > 0.6 -> SoundClass.AMBIENT
            dur < 0.6 -> SoundClass.MOVEMENT
            else -> SoundClass.UNKNOWN
        }
        val conf = if (type == SoundClass.SNORE) 0.35 else 0.25
        return Classification(type, conf, if (type == SoundClass.SNORE) "Détection acoustique (sans IA)" else null, emptyMap(), false)
    }

    private fun applyPersonal(base: Classification, fp: DoubleArray?): Classification {
        val examples = personal
        if (fp == null || examples.size < 3) return base
        val nearest = examples.map { it to distance(fp, it.vector) }.sortedBy { it.second }.take(3)
        if (nearest.first().second > 0.9) return base
        val votes = nearest.filter { it.second < 1.2 }.groupingBy { it.first.label }.eachCount()
        val (label, count) = votes.maxByOrNull { it.value } ?: return base
        return if (count >= 2 && label != base.type)
            base.copy(type = label, confidence = 0.6, detail = "Corrigé d'après vos annotations")
        else base
    }

    companion object {
        fun distance(a: DoubleArray, b: DoubleArray): Double {
            var s = 0.0
            for (i in 0 until minOf(a.size, b.size)) { val d = a[i] - b[i]; s += d * d }
            return sqrt(s / max(1, minOf(a.size, b.size)))
        }
        fun encode(v: DoubleArray) = v.joinToString(",") { "%.3f".format(java.util.Locale.ROOT, it) }
        fun decode(s: String?): DoubleArray? = s?.takeIf { it.isNotBlank() }?.split(',')?.mapNotNull { it.toDoubleOrNull() }?.toDoubleArray()
    }
}
