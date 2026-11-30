package com.nx.sleep.audio

import android.content.Context
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/** YAMNet (Google, Apache 2.0) exécuté localement via LiteRT : aucune donnée ne quitte le téléphone. */
class YamnetModel private constructor(private val interpreter: Interpreter, override val labels: List<String>) : AudioModel {
    private val input = ByteBuffer.allocateDirect(15600 * 4).order(ByteOrder.nativeOrder())
    private val output = Array(1) { FloatArray(labels.size) }

    @Synchronized
    override fun scores(window: FloatArray): FloatArray {
        input.rewind()
        for (i in 0 until 15600) input.putFloat(if (i < window.size) window[i] else 0f)
        input.rewind()
        interpreter.run(input, output)
        return output[0].copyOf()
    }

    override fun close() = interpreter.close()

    companion object {
        fun load(context: Context): YamnetModel? = try {
            val fd = context.assets.openFd("yamnet.tflite")
            val buffer = FileInputStream(fd.fileDescriptor).channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
            val labels = context.assets.open("yamnet_labels.txt").bufferedReader().readLines().map { it.trim() }.filter { it.isNotEmpty() }
            val opts = Interpreter.Options().setNumThreads(2)
            YamnetModel(Interpreter(buffer, opts), labels)
        } catch (t: Throwable) {
            android.util.Log.e("NxSleep", "YAMNet indisponible", t); null
        }
    }
}
