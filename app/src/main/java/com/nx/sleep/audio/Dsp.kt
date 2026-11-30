package com.nx.sleep.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** FFT radix-2 en place (réel + imaginaire). */
class Fft(val size: Int) {
    init { require(size > 0 && size and (size - 1) == 0) { "size must be a power of two" } }
    private val cosT = DoubleArray(size / 2) { cos(2 * PI * it / size) }
    private val sinT = DoubleArray(size / 2) { -sin(2 * PI * it / size) }
    private val window = DoubleArray(size) { 0.5 - 0.5 * cos(2 * PI * it / (size - 1)) }

    fun transform(re: DoubleArray, im: DoubleArray) {
        var j = 0
        for (i in 1 until size) {
            var bit = size shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) { var t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t }
        }
        var len = 2
        while (len <= size) {
            val half = len / 2; val step = size / len
            var i = 0
            while (i < size) {
                for (k in 0 until half) {
                    val wr = cosT[k * step]; val wi = sinT[k * step]
                    val xr = re[i + k + half] * wr - im[i + k + half] * wi
                    val xi = re[i + k + half] * wi + im[i + k + half] * wr
                    re[i + k + half] = re[i + k] - xr; im[i + k + half] = im[i + k] - xi
                    re[i + k] += xr; im[i + k] += xi
                }
                i += len
            }
            len = len shl 1
        }
    }

    /** Spectre de puissance (size/2 bins) d'un bloc PCM 16 bits, fenêtré (Hann). */
    fun powerSpectrum(pcm: ShortArray, offset: Int, count: Int, out: DoubleArray) {
        val re = DoubleArray(size); val im = DoubleArray(size)
        val n = minOf(count, size)
        for (i in 0 until n) re[i] = pcm[offset + i] / 32768.0 * window[i * (size - 1) / max(1, n - 1)]
        transform(re, im)
        for (k in 0 until size / 2) out[k] = re[k] * re[k] + im[k] * im[k]
    }
}

/** Banc de filtres Mel (log-énergies), utilisé pour les empreintes acoustiques des événements. */
class MelBank(val bands: Int, fftSize: Int, sampleRate: Int, fMin: Double = 60.0, fMax: Double = 4000.0) {
    private val filters: Array<DoubleArray>
    init {
        fun mel(f: Double) = 2595 * log10(1 + f / 700)
        fun hz(m: Double) = 700 * (Math.pow(10.0, m / 2595) - 1)
        val bins = fftSize / 2
        val pts = DoubleArray(bands + 2) { hz(mel(fMin) + (mel(fMax) - mel(fMin)) * it / (bands + 1)) }
        val idx = pts.map { (it / (sampleRate / 2.0) * bins).coerceIn(0.0, bins - 1.0) }
        filters = Array(bands) { b ->
            DoubleArray(bins) { k ->
                val l = idx[b]; val c = idx[b + 1]; val r = idx[b + 2]
                when {
                    k < l || k > r -> 0.0
                    k <= c -> if (c > l) (k - l) / (c - l) else 1.0
                    else -> if (r > c) (r - k) / (r - c) else 1.0
                }
            }
        }
    }
    fun apply(power: DoubleArray, out: DoubleArray) {
        for (b in 0 until bands) {
            var s = 0.0; val f = filters[b]
            for (k in f.indices) if (f[k] != 0.0) s += f[k] * power[k]
            out[b] = ln(s + 1e-10)
        }
    }
}

/** Caractéristiques d'une trame de 100 ms. */
data class FrameFeatures(
    val db: Double,          // niveau RMS en dBFS
    val lowRatio: Double,    // part d'énergie 60–500 Hz (ronflements, respiration grave)
    val centroidHz: Double,  // centroïde spectral
    val flatness: Double,    // planéité spectrale (bruit blanc/ventilateur ≈ 1, son tonal ≈ 0)
)

class FrameAnalyzer(val sampleRate: Int = 16000, val fftSize: Int = 2048) {
    private val fft = Fft(fftSize)
    private val power = DoubleArray(fftSize / 2)
    val mel = MelBank(16, fftSize, sampleRate)
    val melOut = DoubleArray(16)

    fun analyze(pcm: ShortArray, offset: Int = 0, count: Int = pcm.size): FrameFeatures {
        var sum = 0.0
        for (i in offset until offset + count) { val v = pcm[i].toDouble(); sum += v * v }
        val rms = sqrt(sum / max(1, count))
        val db = 20 * log10(max(1.0, rms) / 32768.0)
        fft.powerSpectrum(pcm, offset, count, power)
        val hzPerBin = sampleRate.toDouble() / fftSize
        var total = 0.0; var low = 0.0; var weighted = 0.0; var logSum = 0.0; var n = 0
        for (k in power.indices) {
            val f = k * hzPerBin
            if (f < 60 || f > 4000) continue
            val p = power[k]
            total += p; weighted += p * f
            if (f <= 500) low += p
            logSum += ln(p + 1e-12); n++
        }
        val mean = total / max(1, n)
        val geo = exp(logSum / max(1, n))
        mel.apply(power, melOut)
        return FrameFeatures(
            db = db,
            lowRatio = if (total > 0) low / total else 0.0,
            centroidHz = if (total > 0) weighted / total else 0.0,
            flatness = if (mean > 0) (geo / mean).coerceIn(0.0, 1.0) else 1.0,
        )
    }
}

/**
 * Plancher de bruit adaptatif : descend vite vers les silences, monte très lentement,
 * pour qu'un ventilateur ou un climatiseur stationnaire soit absorbé dans le fond sonore.
 */
class NoiseFloor(initialDb: Double = -60.0) {
    var value = initialDb; private set
    fun update(db: Double, stationary: Boolean = false) {
        value = when {
            db < value -> 0.9 * value + 0.1 * db
            stationary -> 0.97 * value + 0.03 * db // bruit continu et plat (ventilateur) : absorbé en quelques secondes
            else -> 0.9995 * value + 0.0005 * db
        }
    }
}

/**
 * Estimation de la fréquence respiratoire par autocorrélation de l'enveloppe sonore
 * (10 valeurs/s) sur une fenêtre de 60 s, bornée à 7,5–25 respirations/min.
 * Retourne null si le signal n'est pas exploitable (pas de périodicité nette).
 */
object BreathingRate {
    data class Estimate(val bpm: Double, val confidence: Double)

    fun estimate(envelope: DoubleArray, rateHz: Double = 10.0, minBpm: Double = 7.5, maxBpm: Double = 25.0): Estimate? {
        val n = envelope.size
        if (n < rateHz * 20) return null
        val mean = envelope.average()
        val x = DoubleArray(n) { envelope[it] - mean }
        var energy = 0.0; for (v in x) energy += v * v
        if (energy / n < 0.25) return null // enveloppe quasi plate (< 0,5 dB d'écart-type) : rien à mesurer
        val minLag = (60.0 / maxBpm * rateHz).toInt()
        val maxLag = minOf((60.0 / minBpm * rateHz).toInt(), n / 2)
        val ac = DoubleArray(maxLag + 2)
        for (lag in minLag - 1..maxLag + 1) {
            if (lag <= 0 || lag >= n) continue
            var s = 0.0
            for (i in 0 until n - lag) s += x[i] * x[i + lag]
            ac[lag] = s / energy * n / (n - lag)
        }
        val peaks = (minLag..maxLag).filter { ac[it] > ac[it - 1] && ac[it] >= ac[it + 1] }
        val maxVal = peaks.maxOfOrNull { ac[it] } ?: return null
        // Les multiples de la période donnent des pics presque aussi hauts : on retient le plus court pic
        // proche du maximum, pour éviter de diviser la fréquence par 2 ou 3 (erreur d'octave).
        val best = peaks.first { ac[it] >= 0.85 * maxVal }
        val bestVal = ac[best]
        if (bestVal < 0.3) return null
        // Interpolation parabolique pour une précision sub-échantillon
        val a = ac[best - 1]; val b = ac[best]; val c = ac[best + 1]
        val denom = a - 2 * b + c
        val shift = if (denom != 0.0) (0.5 * (a - c) / denom).coerceIn(-0.5, 0.5) else 0.0
        val period = (best + shift) / rateHz
        return Estimate(60.0 / period, bestVal.coerceIn(0.0, 1.0))
    }
}

/** Tampon circulaire PCM adressé par position absolue d'échantillon (pré-enregistrement des clips). */
class PcmRing(val capacity: Int) {
    private val data = ShortArray(capacity)
    var written = 0L; private set
    fun write(src: ShortArray, count: Int) {
        for (i in 0 until count) data[((written + i) % capacity).toInt()] = src[i]
        written += count
    }
    fun read(from: Long, to: Long): ShortArray {
        val start = maxOf(from, written - capacity, 0L)
        val end = minOf(to, written)
        if (end <= start) return ShortArray(0)
        return ShortArray((end - start).toInt()) { data[((start + it) % capacity).toInt()] }
    }
}
