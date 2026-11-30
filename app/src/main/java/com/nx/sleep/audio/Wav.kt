package com.nx.sleep.audio

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

object Wav {
    fun write(file: File, pcm: ShortArray, sampleRate: Int = 16000) {
        file.parentFile?.mkdirs()
        val bb = ByteBuffer.allocate(44 + pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        header(bb, pcm.size * 2L, sampleRate)
        for (s in pcm) bb.putShort(s)
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeBytes(bb.array())
        tmp.renameTo(file)
    }

    fun header(bb: ByteBuffer, dataBytes: Long, sampleRate: Int) {
        bb.put("RIFF".toByteArray()); bb.putInt((dataBytes + 36).toInt()); bb.put("WAVE".toByteArray())
        bb.put("fmt ".toByteArray()); bb.putInt(16); bb.putShort(1); bb.putShort(1)
        bb.putInt(sampleRate); bb.putInt(sampleRate * 2); bb.putShort(2); bb.putShort(16)
        bb.put("data".toByteArray()); bb.putInt(dataBytes.toInt())
    }

    /** Lit un WAV PCM 16 bits mono (ou stéréo, mixé). */
    fun read(file: File): Pair<ShortArray, Int> {
        RandomAccessFile(file, "r").use { raf ->
            val bytes = ByteArray(raf.length().toInt()); raf.readFully(bytes)
            return parse(bytes)
        }
    }

    fun parse(bytes: ByteArray): Pair<ShortArray, Int> {
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 12; var rate = 16000; var channels = 1
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4); val size = bb.getInt(pos + 4)
            if (id == "fmt ") { channels = bb.getShort(pos + 10).toInt(); rate = bb.getInt(pos + 12) }
            if (id == "data") {
                val n = minOf(size, bytes.size - pos - 8) / 2 / channels
                val out = ShortArray(n) { i ->
                    var s = 0; for (c in 0 until channels) s += bb.getShort(pos + 8 + (i * channels + c) * 2); (s / channels).toShort()
                }
                return out to rate
            }
            pos += 8 + size + (size and 1)
        }
        return ShortArray(0) to rate
    }

    /** Enveloppe (max absolu normalisé) en [buckets] colonnes, pour l'affichage de la forme d'onde. */
    fun envelope(pcm: ShortArray, buckets: Int): FloatArray {
        if (pcm.isEmpty()) return FloatArray(buckets)
        val per = maxOf(1, pcm.size / buckets)
        val out = FloatArray(buckets) { b ->
            var m = 0; val s = b * per; val e = minOf(pcm.size, s + per)
            for (i in s until e) { val v = kotlin.math.abs(pcm[i].toInt()); if (v > m) m = v }
            m / 32768f
        }
        val peak = out.maxOrNull()?.takeIf { it > 0 } ?: 1f
        return FloatArray(buckets) { (out[it] / peak).coerceIn(0.02f, 1f) }
    }
}
