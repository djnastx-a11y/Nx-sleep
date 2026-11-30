package com.nx.sleep

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Générateur de signaux de test synthétiques (16 kHz). Utilisé uniquement par les tests :
 * l'application n'affiche jamais de données synthétiques.
 */
class Synth(seed: Int = 1, val rate: Int = 16000) {
    private val rnd = Random(seed)
    fun noise(amp: Double) = (rnd.nextDouble() * 2 - 1) * amp

    /** Bruit de fond (−60 dBFS env.) + bouffées de respiration (bruit filtré passe-bas) à [bpm]. */
    fun breathingFrame(t: Double, bpm: Double, floorAmp: Double = 30.0, breathAmp: Double = 260.0): Double {
        val phase = (t * bpm / 60.0) % 1.0
        val env = if (phase < 0.4) sin(phase / 0.4 * PI) else 0.25 * sin((phase - 0.4) / 0.6 * PI)
        return noise(floorAmp) + env * breathAmp * lowNoise()
    }
    private var lp = 0.0
    fun lowNoise(): Double { lp = 0.92 * lp + 0.08 * (rnd.nextDouble() * 2 - 1) * 6; return lp }

    /** Ronflement synthétique : son harmonique grave (~110 Hz + harmoniques) modulé, durée [dur] s. */
    fun snore(localT: Double, dur: Double, amp: Double = 6000.0): Double {
        if (localT < 0 || localT > dur) return 0.0
        val env = sin(localT / dur * PI)
        val f0 = 105.0
        var s = 0.0
        for (h in 1..6) s += sin(2 * PI * f0 * h * localT) / h
        val buzz = 0.6 + 0.4 * sin(2 * PI * 28 * localT)
        return amp * env * buzz * s / 2.0
    }

    /** Bruit large bande impulsionnel (mouvement, froissement). */
    fun rustle(localT: Double, dur: Double, amp: Double = 3000.0): Double =
        if (localT < 0 || localT > dur) 0.0 else noise(amp) * exp(-localT * 3)

    fun frames(seconds: Double, gen: (Double) -> Double): Sequence<ShortArray> = sequence {
        val frame = rate / 10
        val total = (seconds * rate).toLong()
        var i = 0L
        while (i < total) {
            yield(ShortArray(frame) { k -> gen((i + k).toDouble() / rate).coerceIn(-32768.0, 32767.0).toInt().toShort() })
            i += frame
        }
    }
}
