package app.ocultozap

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

/** Gravador de voz (AAC dentro de .m4a). */
class Recorder(private val ctx: Context) {
    private var rec: MediaRecorder? = null
    private var file: File? = null
    private var startMs = 0L

    val running: Boolean get() = rec != null
    val seconds: Int get() = if (rec == null) 0 else ((System.currentTimeMillis() - startMs) / 1000).toInt()

    fun start(): Boolean {
        return try {
            val f = File(ctx.cacheDir, "rec_${System.currentTimeMillis()}.m4a")
            @Suppress("DEPRECATION")
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(48_000)
            r.setAudioSamplingRate(32_000)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
            rec = r; file = f; startMs = System.currentTimeMillis()
            true
        } catch (e: Exception) {
            release(true)
            false
        }
    }

    /** Para e devolve os bytes + duração; null se muito curto/erro. */
    fun stop(): Pair<ByteArray, Int>? {
        val secs = seconds
        val f = file
        val ok = try { rec?.stop(); true } catch (e: RuntimeException) { false }
        release(false)
        if (!ok || f == null || secs < 1) { f?.delete(); return null }
        val bytes = f.readBytes()
        f.delete()
        return bytes to secs
    }

    fun cancel() { release(true) }

    private fun release(deleteFile: Boolean) {
        try { rec?.release() } catch (_: Exception) {}
        rec = null
        if (deleteFile) file?.delete()
        file = null
    }
}

/** Player de áudios das mensagens (um por vez). */
object AudioPlayer {
    private var mp: MediaPlayer? = null
    var playingId by mutableStateOf<String?>(null)
        private set
    var positionMs by mutableIntStateOf(0)
        private set

    fun toggle(id: String, url: String, onError: () -> Unit) {
        if (playingId == id) { stop(); return }
        stop()
        try {
            val p = MediaPlayer()
            p.setDataSource(url)
            p.setOnPreparedListener { it.start(); playingId = id }
            p.setOnCompletionListener { stop() }
            p.setOnErrorListener { _, _, _ -> stop(); onError(); true }
            p.prepareAsync()
            mp = p
        } catch (e: Exception) {
            stop(); onError()
        }
    }

    fun poll() {
        positionMs = try { mp?.currentPosition ?: 0 } catch (_: Exception) { 0 }
    }

    fun stop() {
        try { mp?.release() } catch (_: Exception) {}
        mp = null
        playingId = null
        positionMs = 0
    }
}
