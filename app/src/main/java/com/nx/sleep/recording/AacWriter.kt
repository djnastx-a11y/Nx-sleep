package com.nx.sleep.recording

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * Encodeur AAC-LC écrivant un flux ADTS : chaque trame est autonome, le fichier reste lisible
 * même si l'application est tuée en pleine nuit (contrairement à un MP4 non finalisé).
 */
class AacWriter(file: File, private val sampleRate: Int, bitrate: Int) {
    private val out = BufferedOutputStream(FileOutputStream(file, true), 64 * 1024)
    private val codec: MediaCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
        val fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16 * 1024)
        }
        configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        start()
    }
    private val info = MediaCodec.BufferInfo()
    private var ptsUs = 0L
    private val freqIdx = intArrayOf(96000, 88200, 64000, 48000, 44100, 32000, 24000, 22050, 16000, 12000, 11025, 8000).indexOf(sampleRate).coerceAtLeast(0)

    fun write(pcm: ShortArray, count: Int) {
        var offset = 0
        while (offset < count) {
            val idx = codec.dequeueInputBuffer(10_000)
            if (idx < 0) { drain(); continue }
            val buf = codec.getInputBuffer(idx)!!.order(java.nio.ByteOrder.LITTLE_ENDIAN)
            buf.clear()
            val n = minOf(count - offset, buf.capacity() / 2)
            for (i in 0 until n) buf.putShort(pcm[offset + i])
            codec.queueInputBuffer(idx, 0, n * 2, ptsUs, 0)
            ptsUs += n * 1_000_000L / sampleRate
            offset += n
        }
        drain()
    }

    private fun drain(endOfStream: Boolean = false) {
        while (true) {
            val idx = codec.dequeueOutputBuffer(info, if (endOfStream) 10_000 else 0)
            if (idx < 0) { if (!endOfStream || idx == MediaCodec.INFO_TRY_AGAIN_LATER) return else continue }
            val buf = codec.getOutputBuffer(idx)!!
            if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0) {
                val len = info.size + 7
                val h = ByteArray(7)
                h[0] = 0xFF.toByte(); h[1] = 0xF1.toByte()
                h[2] = ((1 shl 6) or (freqIdx shl 2) or (1 shr 2)).toByte()
                h[3] = (((1 and 3) shl 6) or (len shr 11)).toByte()
                h[4] = ((len shr 3) and 0xFF).toByte()
                h[5] = (((len and 7) shl 5) or 0x1F).toByte()
                h[6] = 0xFC.toByte()
                out.write(h)
                val data = ByteArray(info.size)
                buf.position(info.offset); buf.get(data)
                out.write(data)
            }
            val eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
            codec.releaseOutputBuffer(idx, false)
            if (eos) return
        }
    }

    fun flush() = out.flush()

    fun close() {
        try {
            val idx = codec.dequeueInputBuffer(10_000)
            if (idx >= 0) codec.queueInputBuffer(idx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            drain(endOfStream = true)
        } catch (_: Exception) {
        }
        runCatching { codec.stop() }; runCatching { codec.release() }
        runCatching { out.flush(); out.close() }
    }
}
