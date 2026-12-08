package io.github.meiiie.hoctiengnhat.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.PlaybackParams
import android.speech.tts.TextToSpeech
import java.util.Locale

/** Plays bundled word audio, falling back to the device Japanese voice. */
class Player(private val ctx: Context) {
    private var mp: MediaPlayer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var onEnd: (() -> Unit)? = null

    init {
        tts = TextToSpeech(ctx) { s ->
            if (s == TextToSpeech.SUCCESS) { ttsReady = tts?.setLanguage(Locale.JAPANESE)?.let { it >= 0 } ?: false }
        }
    }

    fun play(asset: String, text: String? = null, slow: Boolean = false, done: (() -> Unit)? = null) {
        stop()
        onEnd = done
        try {
            val fd = ctx.assets.openFd(asset)
            val p = MediaPlayer()
            p.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
            fd.close()
            p.setOnCompletionListener { finish() }
            p.setOnErrorListener { _, _, _ -> finish(); true }
            p.prepare()
            if (slow) try { p.playbackParams = PlaybackParams().setSpeed(0.7f) } catch (_: Exception) {}
            p.start()
            mp = p
        } catch (e: Exception) {
            if (text != null) speak(text, slow) else finish()
        }
    }

    fun speak(text: String, slow: Boolean = false) {
        val t = tts
        if (t == null || !ttsReady) { finish(); return }
        t.setSpeechRate(if (slow) 0.7f else 1f)
        t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "u")
    }

    private fun finish() { val d = onEnd; onEnd = null; releasePlayer(); d?.invoke() }

    private fun releasePlayer() { try { mp?.release() } catch (_: Exception) {}; mp = null }

    fun stop() { onEnd = null; releasePlayer(); tts?.stop() }

    /** Plays raw 16 kHz mono float PCM (the learner's own recording). */
    fun playPcm(pcm: FloatArray) {
        stop()
        Thread {
            val n = pcm.size
            val track = android.media.AudioTrack.Builder()
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(16000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(n * 4).setTransferMode(android.media.AudioTrack.MODE_STATIC).build()
            track.write(pcm, 0, n, android.media.AudioTrack.WRITE_BLOCKING)
            track.play()
            Thread.sleep(n * 1000L / 16000 + 150)
            track.release()
        }.start()
    }

    fun release() { stop(); tts?.shutdown(); tts = null }
}

/** 16 kHz mono float recorder with a hard length cap. */
class Recorder {
    private var rec: AudioRecord? = null
    private var thread: Thread? = null
    @Volatile private var running = false
    private val chunks = ArrayList<FloatArray>()
    @Volatile var level = 0f

    @SuppressLint("MissingPermission")
    fun start(maxSec: Int = 8): Boolean {
        val min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_FLOAT)
        if (min <= 0) return false
        val r = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_FLOAT, min * 2)
        } catch (e: Exception) { return false }
        if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); return false }
        rec = r; chunks.clear(); running = true; r.startRecording()
        thread = Thread {
            val buf = FloatArray(1600); var total = 0
            while (running && total < 16000 * maxSec) {
                val n = r.read(buf, 0, buf.size, AudioRecord.READ_BLOCKING)
                if (n <= 0) break
                chunks.add(buf.copyOf(n)); total += n
                var s = 0f; for (i in 0 until n) s += buf[i] * buf[i]
                level = kotlin.math.sqrt(s / n)
            }
            running = false
        }.also { it.start() }
        return true
    }

    val active get() = running

    fun stop(): FloatArray {
        running = false
        thread?.join(500)
        try { rec?.stop() } catch (_: Exception) {}
        rec?.release(); rec = null
        val out = FloatArray(chunks.sumOf { it.size })
        var o = 0; for (c in chunks) { c.copyInto(out, o); o += c.size }
        chunks.clear(); level = 0f
        return out
    }
}
