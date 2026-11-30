package com.nx.sleep.audio

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

data class EpochData(
    val startMs: Long, val meanDb: Double, val peakDb: Double, val floorDb: Double,
    val activity: Double, val events: Int, val bpm: Double?, val bpmConfidence: Double,
)

data class RawEvent(
    val startMs: Long, val endMs: Long, val peakDb: Double, val meanDb: Double, val floorDb: Double,
    val lowRatio: Double, val flatness: Double, val fingerprint: DoubleArray,
    /** Audio de l'événement seul (pour la classification). */
    val pcm: ShortArray,
    /** Audio du clip à conserver (1 s avant, 0,5 s après). */
    val clip: ShortArray, val clipStartMs: Long,
) {
    val durationSec get() = (endMs - startMs) / 1000.0
}

/** Silence inhabituel après une respiration régulière (expérimental, jamais un diagnostic). */
data class IrregularSilence(val startMs: Long, val endMs: Long, val endedWithLoudSound: Boolean, val confidence: Double)

interface EngineListener {
    fun onEpoch(epoch: EpochData) {}
    fun onEvent(event: RawEvent) {}
    fun onIrregular(silence: IrregularSilence) {}
}

/**
 * Cœur de l'analyse nocturne, indépendant d'Android (testable sur JVM).
 * Reçoit des trames de 100 ms, maintient le bruit de fond, segmente les événements,
 * estime la respiration et agrège des époques de 30 s.
 */
class RecordingEngine(
    private val startMs: Long,
    sensitivity: Float,
    initialFloorDb: Double,
    private val listener: EngineListener,
    val sampleRate: Int = 16000,
) {
    val frameSize = sampleRate / 10
    private val analyzer = FrameAnalyzer(sampleRate)
    private val floor = NoiseFloor(initialFloorDb)
    private val marginDb = 15.0 - 9.0 * sensitivity.coerceIn(0f, 1f)
    private val ring = PcmRing(sampleRate * 16)
    private var samples = 0L

    // État live (lu par l'UI)
    @Volatile var levelDb = -90.0; private set
    @Volatile var floorDb = initialFloorDb; private set
    @Volatile var active = false; private set
    @Volatile var lastBpm: Double? = null; private set
    @Volatile var lastBpmConfidence = 0.0; private set

    // Événement en cours
    private var run = 0
    private var inEvent = false
    private var evStartSample = 0L
    private var evLastActiveSample = 0L
    private var evQuiet = 0
    private var evFrames = 0
    private var evPeak = -120.0
    private var evEnergy = 0.0
    private var evLow = 0.0
    private var evFlat = 0.0
    private var evCentroid = 0.0
    private val evMel = DoubleArray(16)
    private var evFloor = 0.0

    // Époque en cours
    private var epFrames = 0
    private var epEnergy = 0.0
    private var epPeak = -120.0
    private var epActive = 0
    private var epEvents = 0
    private var epFloorSum = 0.0
    private val epBpm = ArrayList<Pair<Double, Double>>()
    private var epStartSample = 0L

    // Respiration
    private val env = DoubleArray(600)
    private var envCount = 0L
    private var regularUntilSample = -1L
    private var silenceFrames = 0
    private var silenceStartSample = -1L
    private var lastIrregularSample = -1_000_000L

    private fun ms(sample: Long) = startMs + sample * 1000 / sampleRate

    fun feedFrame(pcm: ShortArray, count: Int = pcm.size) {
        ring.write(pcm, count)
        val frameStart = samples
        samples += count
        val f = analyzer.analyze(pcm, 0, count)
        levelDb = f.db
        val above = f.db - floor.value
        val isActive = f.db > -75 && above > marginDb
        active = isActive

        // --- segmentation des événements ---
        if (!inEvent) {
            if (isActive) {
                run++
                if (run >= 2) startEvent(frameStart - frameSize)
            } else run = 0
        }
        if (inEvent) {
            evFrames++
            val e = 10.0.pow(f.db / 10)
            evEnergy += e; evLow += f.lowRatio * e; evFlat += f.flatness; evCentroid += f.centroidHz * e
            for (i in 0 until 16) evMel[i] += analyzer.melOut[i]
            if (f.db > evPeak) evPeak = f.db
            if (isActive) { evQuiet = 0; evLastActiveSample = samples } else evQuiet++
            if (evQuiet >= 8 || evFrames >= 120) endEvent()
        }
        // Un bruit stationnaire (ventilateur) qui dure : on l'absorbe plus vite dans le fond.
        val stationary = inEvent && evFrames > 60 && evFlat / evFrames > 0.45
        if (stationary) floor.update(f.db, stationary = true) else if (!inEvent) floor.update(f.db) else floor.update(minOf(f.db, floor.value + 0.5))
        floorDb = floor.value

        // --- respiration ---
        val envVal = above.coerceIn(0.0, 30.0)
        env[(envCount % env.size).toInt()] = envVal
        envCount++
        if (envCount % 100 == 0L && envCount >= 300) estimateBreathing()
        trackSilence(envVal, f.db, frameStart)

        // --- époque ---
        epFrames++
        epEnergy += 10.0.pow(f.db / 10)
        if (f.db > epPeak) epPeak = f.db
        if (isActive) epActive++
        epFloorSum += floor.value
        if (epFrames >= 300) flushEpoch()
    }

    private fun startEvent(atSample: Long) {
        inEvent = true; run = 0
        evStartSample = max(0, atSample); evLastActiveSample = samples
        evQuiet = 0; evFrames = 0; evPeak = -120.0; evEnergy = 0.0; evLow = 0.0; evFlat = 0.0; evCentroid = 0.0
        evMel.fill(0.0); evFloor = floor.value
        epEvents++
    }

    private fun endEvent() {
        inEvent = false
        val end = evLastActiveSample
        val frames = max(1, evFrames)
        val meanDb = 10 * log10(evEnergy / frames + 1e-12)
        val melMean = DoubleArray(16) { evMel[it] / frames }
        val avg = melMean.average()
        val lowRatio = if (evEnergy > 0) evLow / evEnergy else 0.0
        val flat = evFlat / frames
        val centroid = if (evEnergy > 0) evCentroid / evEnergy else 0.0
        val dur = (end - evStartSample).toDouble() / sampleRate
        val fp = DoubleArray(20)
        for (i in 0 until 16) fp[i] = (melMean[i] - avg) / 5.0
        fp[16] = lowRatio; fp[17] = flat; fp[18] = centroid / 4000.0; fp[19] = minOf(dur, 10.0) / 10.0
        if (dur < 0.25) return
        val pcm = ring.read(evStartSample, end)
        val clipFrom = max(0, evStartSample - sampleRate)
        val clip = ring.read(clipFrom, end + sampleRate / 2)
        listener.onEvent(
            RawEvent(ms(evStartSample), ms(end), evPeak, meanDb, evFloor, lowRatio, flat, fp, pcm, clip, ms(max(clipFrom, ring.written - ring.capacity)))
        )
    }

    private fun estimateBreathing() {
        val n = minOf(envCount, env.size.toLong()).toInt()
        val ordered = DoubleArray(n) { env[((envCount - n + it) % env.size).toInt()] }
        val est = BreathingRate.estimate(ordered)
        lastBpm = est?.bpm; lastBpmConfidence = est?.confidence ?: 0.0
        if (est != null) {
            epBpm += est.bpm to est.confidence
            if (est.confidence >= 0.5) regularUntilSample = samples + sampleRate * 30L
        }
    }

    private fun trackSilence(envVal: Double, db: Double, frameStart: Long) {
        if (envVal < 1.5) {
            if (silenceFrames == 0) silenceStartSample = frameStart
            silenceFrames++
            return
        }
        val longSilence = silenceFrames >= 100 // ≥ 10 s
        val afterRegular = silenceStartSample in 0..regularUntilSample
        if (longSilence && afterRegular && silenceStartSample - lastIrregularSample > sampleRate * 60L) {
            val loud = envVal > 10
            listener.onIrregular(IrregularSilence(ms(silenceStartSample), ms(frameStart), loud, if (loud) 0.55 else 0.3))
            lastIrregularSample = silenceStartSample
        }
        silenceFrames = 0
    }

    private fun flushEpoch() {
        if (epFrames == 0) return
        val good = epBpm.filter { it.second >= 0.4 }
        val bpm = good.map { it.first }.sorted().let { if (it.isEmpty()) null else it[it.size / 2] }
        val conf = if (good.isEmpty()) epBpm.maxOfOrNull { it.second } ?: 0.0 else good.map { it.second }.average()
        val activity = epActive.toDouble() / epFrames
        listener.onEpoch(
            EpochData(
                ms(epStartSample), 10 * log10(epEnergy / epFrames + 1e-12), epPeak, epFloorSum / epFrames,
                activity, epEvents, if (activity > 0.6) null else bpm, if (activity > 0.6) 0.0 else conf,
            )
        )
        epFrames = 0; epEnergy = 0.0; epPeak = -120.0; epActive = 0; epEvents = 0; epFloorSum = 0.0; epBpm.clear()
        epStartSample = samples
    }

    /** À appeler en fin de nuit : termine l'événement et l'époque en cours. */
    fun finish() {
        if (inEvent) endEvent()
        if (epFrames >= 50) flushEpoch()
    }

    val elapsedMs get() = samples * 1000 / sampleRate
}
