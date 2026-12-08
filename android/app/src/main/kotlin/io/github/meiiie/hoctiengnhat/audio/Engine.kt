package io.github.meiiie.hoctiengnhat.audio

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import io.github.meiiie.hoctiengnhat.core.Phone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.FloatBuffer

/** On-device Japanese phoneme recogniser (japanese-hubert-base-phoneme-ctc-v4, ONNX q4, ~63 MB, downloaded once). */
class Engine(private val ctx: Context) {
    companion object {
        const val MODEL_URL = "https://huggingface.co/air-air/japanese-hubert-base-phoneme-ctc-v4-ONNX/resolve/a36617c5fbf7cfde02caa067716961c03cf4d87e/onnx/model_q4.onnx"
        const val PAD = 2400
    }

    private val file = File(ctx.filesDir, "engine/model_q4.onnx")
    private var env: OrtEnvironment? = null
    private var session: OrtSession? = null
    private var vocab: Map<String, Int>? = null

    val downloaded get() = file.exists() && file.length() > 1_000_000

    suspend fun download(progress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "model.part")
        val c = URL(MODEL_URL).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 30000
        try {
            if (c.responseCode != 200) throw java.io.IOException("http ${c.responseCode}")
            val total = c.contentLengthLong.takeIf { it > 0 } ?: 63_000_000L
            c.inputStream.use { ins -> tmp.outputStream().use { out ->
                val buf = ByteArray(64 * 1024); var got = 0L; var last = 0L
                while (true) {
                    val n = ins.read(buf); if (n < 0) break
                    out.write(buf, 0, n); got += n
                    if (got - last > 500_000) { last = got; progress((got.toFloat() / total).coerceAtMost(1f)) }
                }
            } }
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
        } finally { c.disconnect(); tmp.delete() }
    }

    fun forget() { close(); file.delete() }

    private fun ensure() {
        if (session != null) return
        val v = JSONObject(ctx.assets.open("vendor/ja-phone-vocab.json").bufferedReader().use { it.readText() })
        vocab = v.keys().asSequence().associateWith { v.getInt(it) }
        val e = OrtEnvironment.getEnvironment(); env = e
        session = e.createSession(file.absolutePath, OrtSession.SessionOptions())
    }

    class Output(val result: Phone.Result, val pitch: Phone.PitchFit)

    suspend fun run(pcm: FloatArray, kana: String, accent: Int?): Output? = withContext(Dispatchers.Default) {
        ensure()
        val e = env!!; val s = session!!
        val x = FloatArray(pcm.size + 2 * PAD); pcm.copyInto(x, PAD)
        OnnxTensor.createTensor(e, FloatBuffer.wrap(x), longArrayOf(1, x.size.toLong())).use { input ->
            s.run(mapOf("input_values" to input)).use { out ->
                val t = out.get("logits").get() as OnnxTensor
                val shape = t.info.shape
                val frames = shape[1].toInt(); val v = shape[2].toInt()
                val data = FloatArray(frames * v); t.floatBuffer.get(data)
                val res = Phone.score(data, frames, v, vocab!!, kana) ?: return@withContext null
                val frameSec = x.size / 16000.0 / frames
                Output(res, Phone.pitch(pcm, res, frameSec, accent, PAD))
            }
        }
    }

    fun close() { try { session?.close() } catch (_: Exception) {}; session = null }
}
