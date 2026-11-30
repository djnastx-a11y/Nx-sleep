package com.nx.sleep.analysis

import com.nx.sleep.audio.Intensity
import com.nx.sleep.audio.SoundClass
import com.nx.sleep.data.EpochEntity
import com.nx.sleep.data.EventEntity
import com.nx.sleep.data.NightEntity
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class EpochState { CALM, LIGHT, AGITATED, GAP }

data class Segment(val startMs: Long, val endMs: Long, val state: EpochState)

data class SnoreStats(
    val events: Int,
    val totalSec: Double,
    val percentOfNight: Double,
    val score: Int,
    val bySeverity: Map<Intensity, Double>,      // secondes par intensité
    val countBySeverity: Map<Intensity, Int>,
    val loudest: List<EventEntity>,
    val perEpochSec: List<Pair<Long, Double>>,     // (début d'époque, secondes de ronflement)
)

data class BreathingStats(
    val coverage: Double,          // part des époques où le signal respiratoire est exploitable
    val medianBpm: Double?,
    val p10: Double?, val p90: Double?,
    val variability: Double?,      // écart-type des estimations, resp/min
    val regularity: Int?,          // 0–100, uniquement si couverture suffisante
    val confidence: Double,        // confiance globale 0–1
    val series: List<Triple<Long, Double, Double>>, // (temps, bpm, confiance)
    val irregularities: List<EventEntity>,
)

data class NightReport(
    val night: NightEntity,
    val startMs: Long,
    val endMs: Long,
    val durationMin: Int,
    val recordedMin: Int,
    val sleepOnsetMs: Long?,
    val onsetConfidence: Double,
    val latencyMin: Int?,
    val wakeUps: List<Long>,
    val segments: List<Segment>,
    val calmPct: Double,
    val agitatedPct: Double,
    val meanDb: Double?,
    val peakDb: Double?,
    val floorDb: Double?,
    val snore: SnoreStats,
    val breathing: BreathingStats,
    val countsByClass: Map<SoundClass, Int>,
    val sleepScore: Int?,
    val scoreReason: String,
    val dataQuality: Double,
    val modelUsed: Boolean,
)

/**
 * Analyse d'une nuit à partir des seules données acoustiques.
 * Rien ici n'est une mesure médicale : endormissement, réveils et score sont des estimations,
 * et elles ne sont produites que si la quantité et la qualité des données le permettent.
 */
object NightAnalyzer {
    const val EPOCH_MS = 30_000L

    fun analyze(night: NightEntity, epochs: List<EpochEntity>, events: List<EventEntity>): NightReport {
        val start = night.startedAt
        val end = night.endedAt ?: (epochs.lastOrNull()?.let { it.startMs + EPOCH_MS } ?: night.lastHeartbeat)
        val durationMin = ((end - start) / 60000).toInt().coerceAtLeast(0)
        val recordedMin = (epochs.size * EPOCH_MS / 60000).toInt()
        val expectedEpochs = ((end - start) / EPOCH_MS).coerceAtLeast(1)
        val dataQuality = (epochs.size.toDouble() / expectedEpochs).coerceIn(0.0, 1.0)

        val typed = events.map { it to SoundClass.of(it.effectiveType) }
        val disturbing = typed.filter { it.second in setOf(SoundClass.MOVEMENT, SoundClass.SPEECH, SoundClass.COUGH, SoundClass.UNKNOWN) }.map { it.first }

        // États par époque (calme / léger / agité). Les ronflements témoignent d'un sommeil : ils ne rendent pas une époque agitée.
        val sleepSounds = typed.filter { it.second == SoundClass.SNORE || it.second == SoundClass.BREATHING }.map { it.first }
        val states = epochs.map { e ->
            val inEpoch = { ev: EventEntity -> ev.startMs >= e.startMs && ev.startMs < e.startMs + EPOCH_MS }
            val dist = disturbing.count(inEpoch)
            // Une activité sonore faite uniquement de respiration ou de ronflement reste compatible avec le sommeil.
            val unexplained = e.activity > 0.15 && sleepSounds.none(inEpoch)
            val st = when {
                dist >= 2 || e.activity > 0.35 && dist >= 1 -> EpochState.AGITATED
                dist == 1 || unexplained -> EpochState.LIGHT
                else -> EpochState.CALM
            }
            e.startMs to st
        }
        val segments = mergeSegments(states, end)
        val calmPct = if (states.isEmpty()) 0.0 else states.count { it.second == EpochState.CALM } * 100.0 / states.size
        val agitPct = if (states.isEmpty()) 0.0 else states.count { it.second == EpochState.AGITATED } * 100.0 / states.size

        // Endormissement estimé : début de la première période de 15 min sans époque agitée et ≥ 80 % calme.
        var onset: Long? = null
        val win = 30
        if (states.size >= win) {
            for (i in 0..states.size - win) {
                val w = states.subList(i, i + win)
                if (w.none { it.second == EpochState.AGITATED } && w.count { it.second == EpochState.CALM } >= win * 0.8) {
                    onset = w.first().first; break
                }
            }
        }
        val onsetConfidence = when {
            onset == null -> 0.0
            dataQuality < 0.7 -> 0.3
            else -> (0.4 + 0.4 * dataQuality + if (night.modelUsed) 0.1 else 0.0).coerceAtMost(0.85)
        }

        // Réveils potentiels : après l'endormissement, ≥ 2 époques agitées sur 3 consécutives, séparées d'au moins 15 min.
        val wakeUps = mutableListOf<Long>()
        if (onset != null) {
            val after = states.filter { it.first > onset }
            var i = 0
            while (i < after.size - 2) {
                val trio = after.subList(i, i + 3)
                if (trio.count { it.second == EpochState.AGITATED } >= 2) {
                    val t = trio.first().first
                    if (wakeUps.isEmpty() || t - wakeUps.last() > 15 * 60_000) wakeUps += t
                    i += 3
                } else i++
            }
        }

        val snore = snoreStats(typed, epochs, (end - start).coerceAtLeast(1))
        val breathing = breathingStats(epochs, typed)

        val counts = typed.groupingBy { it.second }.eachCount()
        val (score, reason) = sleepScore(durationMin, dataQuality, onset, start, wakeUps.size, agitPct, snore)

        return NightReport(
            night, start, end, durationMin, recordedMin, onset, onsetConfidence,
            onset?.let { ((it - start) / 60000).toInt() }, wakeUps, segments, calmPct, agitPct,
            epochs.takeIf { it.isNotEmpty() }?.map { it.meanDb }?.average(),
            epochs.maxOfOrNull { it.peakDb }, epochs.takeIf { it.isNotEmpty() }?.map { it.floorDb }?.sorted()?.let { it[it.size / 2] },
            snore, breathing, counts, score, reason, dataQuality, night.modelUsed,
        )
    }

    private fun mergeSegments(states: List<Pair<Long, EpochState>>, end: Long): List<Segment> {
        val out = mutableListOf<Segment>()
        for ((i, s) in states.withIndex()) {
            val segEnd = states.getOrNull(i + 1)?.first ?: minOf(end, s.first + EPOCH_MS)
            if (out.isNotEmpty() && s.first - out.last().endMs > EPOCH_MS * 2) out += Segment(out.last().endMs, s.first, EpochState.GAP)
            if (out.isNotEmpty() && out.last().state == s.second) out[out.lastIndex] = out.last().copy(endMs = segEnd)
            else out += Segment(s.first, segEnd, s.second)
        }
        return out
    }

    fun snoreStats(typed: List<Pair<EventEntity, SoundClass>>, epochs: List<EpochEntity>, nightMs: Long): SnoreStats {
        val snores = typed.filter { it.second == SoundClass.SNORE }.map { it.first }
        val bySev = Intensity.entries.associateWith { 0.0 }.toMutableMap()
        val countSev = Intensity.entries.associateWith { 0 }.toMutableMap()
        var weighted = 0.0
        for (s in snores) {
            val sev = Intensity.fromAboveFloor(s.aboveFloorDb)
            bySev[sev] = bySev[sev]!! + s.durationSec
            countSev[sev] = countSev[sev]!! + 1
            weighted += s.durationSec * when (sev) { Intensity.LIGHT -> 1.0; Intensity.MODERATE -> 2.0; Intensity.LOUD -> 3.0 }
        }
        val total = snores.sumOf { it.durationSec }
        val hours = nightMs / 3_600_000.0
        // Indice NX : secondes pondérées par l'intensité, rapportées à la durée de la nuit (0–100).
        val score = if (hours <= 0) 0 else (weighted / (hours * 3600) * 200).roundToInt().coerceIn(0, 100)
        val perEpoch = epochs.map { e ->
            e.startMs to snores.filter { it.startMs >= e.startMs && it.startMs < e.startMs + EPOCH_MS }.sumOf { it.durationSec }
        }
        return SnoreStats(
            snores.size, total, if (nightMs > 0) total * 1000 / nightMs * 100 else 0.0, score, bySev, countSev,
            snores.sortedByDescending { it.peakDb - it.floorDb }.take(5), perEpoch,
        )
    }

    fun breathingStats(epochs: List<EpochEntity>, typed: List<Pair<EventEntity, SoundClass>>): BreathingStats {
        val good = epochs.filter { it.bpm != null && it.bpmConfidence >= 0.4 }
        val coverage = if (epochs.isEmpty()) 0.0 else good.size.toDouble() / epochs.size
        val values = good.mapNotNull { it.bpm }.sorted()
        fun pct(p: Double) = if (values.isEmpty()) null else values[((values.size - 1) * p).roundToInt()]
        val mean = values.takeIf { it.isNotEmpty() }?.average()
        val sd = mean?.let { m -> sqrt(values.sumOf { (it - m) * (it - m) } / values.size) }
        val enough = good.size >= 20 // au moins 10 minutes de signal exploitable
        val regularity = if (enough && sd != null && mean != null) (100 - sd / mean * 400).roundToInt().coerceIn(0, 100) else null
        val confidence = if (good.isEmpty()) 0.0 else (good.map { it.bpmConfidence }.average() * minOf(1.0, coverage * 2.5))
        return BreathingStats(
            coverage, if (enough) pct(0.5) else null, if (enough) pct(0.1) else null, if (enough) pct(0.9) else null,
            if (enough) sd else null, regularity, confidence.coerceIn(0.0, 1.0),
            good.map { Triple(it.startMs, it.bpm!!, it.bpmConfidence) },
            typed.filter { it.second == SoundClass.IRREGULAR }.map { it.first },
        )
    }

    private fun sleepScore(
        durationMin: Int, quality: Double, onset: Long?, start: Long, wakeUps: Int, agitPct: Double, snore: SnoreStats,
    ): Pair<Int?, String> {
        if (durationMin < 180) return null to "Nuit trop courte (moins de 3 h) pour estimer un score."
        if (quality < 0.6) return null to "Enregistrement incomplet : trop de données manquantes pour estimer un score."
        if (onset == null) return null to "Aucune période calme suffisante détectée : score non estimé."
        val asleepMin = durationMin - ((onset - start) / 60000).toInt()
        val h = asleepMin / 60.0
        val durationPts = when {
            h >= 7 && h <= 9 -> 40.0
            h < 7 -> 40.0 * (h / 7.0).coerceIn(0.0, 1.0) * (h / 7.0)
            else -> 40.0 - (h - 9) * 8
        }
        val latency = (onset - start) / 60000
        val latencyPts = when { latency <= 20 -> 15.0; latency <= 45 -> 10.0; latency <= 90 -> 5.0; else -> 0.0 }
        val continuityPts = (30.0 - wakeUps * 5 - agitPct * 0.5).coerceIn(0.0, 30.0)
        val snorePts = 15.0 * (1 - snore.score / 100.0)
        val total = (durationPts.coerceIn(0.0, 40.0) + latencyPts + continuityPts + snorePts).roundToInt().coerceIn(0, 100)
        return total to "Estimation acoustique : durée, endormissement, continuité et ronflements."
    }

    /** Régularité des horaires de coucher sur plusieurs nuits (0–100), null si moins de 3 nuits. */
    fun scheduleRegularity(nights: List<NightEntity>): Int? {
        if (nights.size < 3) return null
        val minutes = nights.map {
            val c = java.util.Calendar.getInstance().apply { timeInMillis = it.startedAt }
            var m = c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE)
            if (m < 12 * 60) m += 24 * 60 // après minuit = même « soirée »
            m.toDouble()
        }
        val mean = minutes.average()
        val sd = sqrt(minutes.sumOf { (it - mean) * (it - mean) } / minutes.size)
        return (100 - sd * 100 / 90).roundToInt().coerceIn(0, 100) // 0 si écart-type ≥ 1 h 30
    }

    fun delta(a: Number?, b: Number?): Double? = if (a == null || b == null) null else a.toDouble() - b.toDouble()
    @Suppress("unused") private fun absMin(a: Long, b: Long) = abs(a - b) / 60000
}
