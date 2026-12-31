package dev.bkar81.nudgely.voice

// Nudgely · speech made ahead of time, so a reminder speaks at once when it rings · © BYK. All Rights Reserved.
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.bkar81.nudgely.data.Extras
import dev.bkar81.nudgely.data.Note
import dev.bkar81.nudgely.data.Store
import dev.bkar81.nudgely.logic.Commands
import dev.bkar81.nudgely.logic.DAYMS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

object VoiceCache {
    fun dir(ctx: Context) = File(ctx.filesDir, "voicecache")
    private fun key(v: String, text: String): String {
        val md = MessageDigest.getInstance("SHA-1").digest("$v|${Store.settings.rate}|${SpeechText.prepare(text)}".toByteArray())
        return md.joinToString("") { "%02x".format(it) }
    }
    fun file(ctx: Context, v: String, text: String) = File(dir(ctx), key(v, text) + ".wav")
    fun cached(ctx: Context, v: String, text: String): File? = file(ctx, v, text).takeIf { it.exists() && it.length() > 100 }

    /** The voice a note speaks with: its own choice, or the Settings voice. Falls back to the Android voice. */
    fun voiceFor(ctx: Context, n: Note?): String {
        // the reminder's own voice, else the Settings voice, else the Android voice
        val own = n?.let { Extras.voiceOf(it.id) }?.ifEmpty { null }
        return listOfNotNull(own, Store.settings.voice).firstOrNull { it == "system" || Neural.usable(ctx, it) } ?: "system"
    }

    /** What a note says when it rings, and when Nudgely follows up. */
    fun ringText(n: Note): String {
        val l = Store.listOf(n)
        return if (Store.canEdit(n)) "Reminder. " + n.title else "Reminder from ${l.name}. " + n.title
    }
    fun followText(n: Note) = Commands.followUp(n.title)

    /** Makes the speech for coming reminders in the background. */
    fun render(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniqueWork("render", ExistingWorkPolicy.APPEND_OR_REPLACE, OneTimeWorkRequestBuilder<RenderWorker>().build())
    }

    /** The speech that should exist now: notes due in the next 3 days, place reminders and the first 60 by time. */
    fun wanted(ctx: Context): List<Triple<String, String, File>> {
        val now = System.currentTimeMillis(); val out = mutableListOf<Triple<String, String, File>>()
        val links = Extras.activeLinks().map { it.note }.toSet()
        Store.notes.filter { !it.done && ((it.due != null && it.due!! < now + 3 * DAYMS) || it.id in links) }.sortedBy { it.due ?: now }.take(60).forEach { n ->
            val v = voiceFor(ctx, n); if (v == "system") return@forEach
            listOf(ringText(n), followText(n)).forEach { t -> out.add(Triple(v, t, file(ctx, v, t))) }
        }
        return out
    }
}

class RenderWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        Store.init(ctx)
        repeat(3) {
            val want = withContext(Dispatchers.Main) { VoiceCache.wanted(ctx) }
            val todo = want.filter { !it.third.exists() }
            // tidy old files
            val keep = want.map { it.third.name }.toSet()
            VoiceCache.dir(ctx).listFiles()?.forEach { f -> if (f.name !in keep && !f.name.startsWith("sample_") && System.currentTimeMillis() - f.lastModified() > 3_600_000) f.delete() }
            if (todo.isEmpty()) return Result.success()
            for ((v, t, f) in todo) {
                if (isStopped) return Result.success()
                runCatching { val (a, sr) = Neural.generate(ctx, v, t); if (a.isNotEmpty()) Wav.write(f, a, sr) }
            }
        }
        return Result.success()
    }
}

/** Records the person's own voice once, and keeps the cleanest part as the voice sample. */
class VoiceRecorder(private val ctx: Context) {
    private var rec: AudioRecord? = null
    @Volatile private var on = false
    private val buf = java.io.ByteArrayOutputStream()
    var rate = 24_000; private set
    @Volatile var level = 0f; private set
    @Volatile var seconds = 0f; private set

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return false
        for (sr in listOf(24_000, 48_000, 44_100, 16_000)) {
            val min = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT); if (min <= 0) continue
            val r = runCatching { AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, sr)) }.getOrNull() ?: continue
            if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); continue }
            rate = sr; rec = r; break
        }
        val r = rec ?: return false
        buf.reset(); on = true; r.startRecording()
        Thread {
            val b = ByteArray(rate / 10 * 2)
            while (on) {
                val n = r.read(b, 0, b.size); if (n <= 0) continue
                buf.write(b, 0, n)
                var sum = 0.0; var i = 0; while (i + 1 < n) { val s = ((b[i + 1].toInt() shl 8) or (b[i].toInt() and 0xff)).toShort() / 32768.0; sum += s * s; i += 2 }
                level = Math.sqrt(sum / (n / 2)).toFloat(); seconds = buf.size() / 2f / rate
                if (seconds > 120) on = false
            }
        }.start()
        return true
    }

    fun stop(): FloatArray {
        on = false; Thread.sleep(150)
        runCatching { rec?.stop() }; runCatching { rec?.release() }; rec = null
        val b = buf.toByteArray(); val out = FloatArray(b.size / 2)
        for (i in out.indices) out[i] = ((b[2 * i + 1].toInt() shl 8) or (b[2 * i].toInt() and 0xff)).toShort() / 32768f
        buf.reset()
        return out
    }

    companion object {
        /**
         * Picks the cleanest stretch of speech, about [target] seconds, from the whole recording:
         * steady speaking, no clipping, few long pauses. The stretch is kept whole.
         */
        fun bestPart(a: FloatArray, sr: Int, target: Float = 15f): Pair<FloatArray, String> {
            val fr = sr / 20 // 50 ms frames
            val n = a.size / fr; if (n < 20) return a to "too short"
            val rms = FloatArray(n); val clip = BooleanArray(n)
            for (i in 0 until n) { var s = 0.0; var c = 0; for (j in i * fr until (i + 1) * fr) { val x = a[j]; s += x * x; if (Math.abs(x) > 0.98f) c++ }; rms[i] = Math.sqrt(s / fr).toFloat(); clip[i] = c > fr / 50 }
            val sorted = rms.sorted(); val noise = sorted[n / 10].coerceAtLeast(1e-4f); val loud = sorted[(n * 0.9).toInt()]
            val thr = maxOf(noise * 3f, loud * 0.12f)
            val speech = BooleanArray(n) { rms[it] > thr }
            val w = (target * 20).toInt().coerceAtMost(n)
            var best = 0; var bestScore = -1e9
            var i = 0
            while (i + w <= n) {
                var sp = 0; var cl = 0; var gap = 0; var maxGap = 0
                for (k in i until i + w) { if (speech[k]) { sp++; gap = 0 } else { gap++; maxGap = maxOf(maxGap, gap) }; if (clip[k]) cl++ }
                val score = sp.toDouble() / w - cl * 0.05 - (if (maxGap > 30) 0.3 else 0.0) - (if (!speech[i]) 0.02 else 0.0)
                if (score > bestScore) { bestScore = score; best = i }
                i += 4
            }
            // keep the stretch as it is (cutting pauses out or boosting peaks made the copied voice sound like someone else),
            // only drop silence at the ends and bring it to a normal speaking level
            var s0 = best; while (s0 < best + w && !speech[s0]) s0++
            var e0 = best + w - 1; while (e0 > s0 && !speech[e0]) e0--
            val from = (maxOf(s0 - 2, 0)) * fr; val to = minOf((e0 + 3) * fr, a.size)
            val out = a.copyOfRange(from, to)
            var ms = 0.0; for (x in out) ms += x * x
            val r = Math.sqrt(ms / out.size.coerceAtLeast(1)).toFloat()
            val pk = out.maxOfOrNull { Math.abs(it) } ?: 1f
            val g = if (r > 1e-4f) minOf(0.1f / r, 0.95f / pk.coerceAtLeast(1e-4f), 8f) else 1f
            val res = FloatArray(out.size) { (out[it] * g).coerceIn(-1f, 1f) }
            val note = when {
                bestScore < 0.45 -> "lots of silence or noise"
                loud < 0.02f -> "very quiet"
                clip.count { it } > n / 20 -> "too loud in places"
                else -> "good"
            }
            return res to note
        }
    }
}
